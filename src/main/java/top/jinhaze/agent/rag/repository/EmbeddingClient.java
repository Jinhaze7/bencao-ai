package top.jinhaze.agent.rag.repository;
import top.jinhaze.agent.config.properties.RagProperties;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import top.jinhaze.agent.common.ApiException;

/** OpenAI-compatible embedding endpoint, independently configured from the chat model. */
@Component
@Slf4j
public class EmbeddingClient {
    private static final int BATCH_SIZE = 16;
    private final RagProperties properties;
    private final RestClient client;

    public EmbeddingClient(RagProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.timeout()).build());
        factory.setReadTimeout(properties.timeout());
        this.client = builder.clone().requestFactory(factory).build();
    }

    public List<List<Double>> embed(List<String> texts) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "请先配置 RAG_EMBEDDING_API_KEY");
        }
        long startedAt = System.nanoTime();
        log.info("开始调用向量服务：model={}, baseUrl={}, 文本数={}, 目标维度={}",
                properties.embeddingModel(), properties.baseUrl(), texts.size(), properties.dimensions());
        List<List<Double>> result = new ArrayList<>();
        try {
            for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
                var batch = texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()));
                JsonNode response = client.post()
                        .uri(properties.baseUrl().replaceAll("/+$", "") + "/embeddings")
                        .headers(headers -> headers.setBearerAuth(properties.apiKey()))
                        .body(Map.of("model", properties.embeddingModel(), "input", batch,
                                "encoding_format", "float", "dimensions", properties.dimensions()))
                        .retrieve().body(JsonNode.class);
                JsonNode data = response == null ? null : response.get("data");
                if (data == null || !data.isArray() || data.size() != batch.size()) {
                    throw new IllegalArgumentException("Invalid embedding response");
                }
                List<List<Double>> ordered = new ArrayList<>(java.util.Collections.nCopies(batch.size(), null));
                for (JsonNode item : data) {
                    if (!item.path("index").isIntegralNumber()) throw new IllegalArgumentException();
                    int index = item.path("index").asInt(-1);
                    if (index < 0 || index >= batch.size() || ordered.get(index) != null
                            || !item.path("embedding").isArray()) throw new IllegalArgumentException();
                    List<Double> vector = new ArrayList<>();
                    for (JsonNode value : item.get("embedding")) {
                        if (!value.isNumber()) throw new IllegalArgumentException();
                        vector.add(value.asDouble());
                    }
                    validate(vector);
                    ordered.set(index, List.copyOf(vector));
                }
                result.addAll(ordered);
            }
            if (!result.isEmpty() && result.stream().anyMatch(v -> v.size() != result.getFirst().size())) {
                throw new IllegalArgumentException("Inconsistent dimensions");
            }
            List<List<Double>> immutable = List.copyOf(result);
            log.info("向量服务调用成功：model={}, 文本数={}, 返回维度={}, 耗时={}ms",
                    properties.embeddingModel(), texts.size(),
                    immutable.isEmpty() ? 0 : immutable.getFirst().size(), (System.nanoTime() - startedAt) / 1_000_000);
            return immutable;
        } catch (RuntimeException exception) {
            // Do not expose provider bodies or authorization headers.
            log.error("知识库向量服务调用失败：model={}, baseUrl={}, 文本数={}, 耗时={}ms",
                    properties.embeddingModel(), properties.baseUrl(), texts.size(),
                    (System.nanoTime() - startedAt) / 1_000_000, exception);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "知识库向量服务调用失败，请检查 Embedding 配置后重试", exception);
        }
    }

    static void validate(List<Double> vector) {
        if (vector == null || vector.isEmpty() || vector.stream().anyMatch(v -> v == null || !Double.isFinite(v))) {
            throw new IllegalArgumentException("Invalid embedding vector");
        }
        double norm = vector.stream().mapToDouble(v -> v * v).sum();
        if (!Double.isFinite(norm) || norm <= 0) {
            throw new IllegalArgumentException("Invalid embedding vector");
        }
    }
}
