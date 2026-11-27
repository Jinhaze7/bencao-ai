package top.jinhaze.agent.websearch;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import top.jinhaze.agent.config.properties.TavilyProperties;

/** Thin client for the Tavily Search REST endpoint. */
@Component
@Slf4j
public class TavilyClient {
    private final TavilyProperties properties;
    private final RestClient client;

    public TavilyClient(TavilyProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.timeout()).build());
        factory.setReadTimeout(properties.timeout());
        this.client = builder.clone().requestFactory(factory).build();
    }

    public record SearchResult(String title, String url, String content, double score) {}

    public record SearchResponse(String answer, List<SearchResult> results) {}

    /**
     * Calls Tavily /search. Never exposes the API key or raw provider error bodies.
     * Throws IllegalStateException with a stable message on any transport/parse failure.
     */
    public SearchResponse search(String query) {
        if (!properties.configured()) {
            throw new IllegalStateException("联网搜索未配置，请设置 TAVILY_API_KEY");
        }
        long startedAt = System.nanoTime();
        log.info("开始联网搜索：queryLen={}, query={}, depth={}, maxResults={}",
                query.length(), excerpt(query, 200), properties.searchDepth(), properties.maxResults());
        try {
            JsonNode response = client.post()
                    .uri(properties.baseUrl().replaceAll("/+$", "") + "/search")
                    .headers(headers -> headers.setBearerAuth(properties.apiKey()))
                    .body(Map.of(
                            "query", query,
                            "search_depth", properties.searchDepth(),
                            "max_results", properties.maxResults(),
                            "include_answer", true))
                    .retrieve().body(JsonNode.class);
            if (response == null) {
                throw new IllegalStateException("empty search response");
            }
            String answer = response.path("answer").isTextual()
                    ? response.path("answer").asText() : "";
            JsonNode results = response.path("results");
            List<SearchResult> parsed = new ArrayList<>();
            if (results.isArray()) {
                for (JsonNode item : results) {
                    String title = item.path("title").asText("");
                    String url = item.path("url").asText("");
                    String content = item.path("content").asText("");
                    double score = item.path("score").isNumber() ? item.path("score").asDouble() : 0;
                    if (!title.isBlank() && !url.isBlank()) {
                        parsed.add(new SearchResult(title, url, content, score));
                    }
                }
            }
            SearchResponse result = new SearchResponse(answer, List.copyOf(parsed));
            log.info("联网搜索完成：queryLen={}, 命中={} 条, 耗时={}ms",
                    query.length(), result.results().size(), elapsedMillis(startedAt));
            return result;
        } catch (Exception exception) {
            logSearchFailure(query, startedAt, exception);
            throw new IllegalStateException("联网搜索请求失败，请稍后重试");
        }
    }

    private void logSearchFailure(String query, long startedAt, Exception exception) {
        // 不记录 API Key 与原始响应体，仅输出足够定位问题的类型与 HTTP 状态。
        Integer status = null;
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof RestClientResponseException http && http.getStatusCode() != null) {
                status = http.getStatusCode().value();
                break;
            }
        }
        Throwable root = exception;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        log.error("联网搜索请求失败：queryLen={}, query={}, 耗时={}ms, type={}, rootCause={}, httpStatus={}",
                query.length(), excerpt(query, 200), elapsedMillis(startedAt),
                exception.getClass().getSimpleName(),
                root == exception ? "-" : root.getClass().getSimpleName(),
                status == null ? "-" : status);
    }

    private static String excerpt(String text, int max) {
        if (text == null) return "(empty)";
        String stripped = text.replaceAll("\\s+", " ").strip();
        return stripped.length() <= max ? stripped : stripped.substring(0, max) + "…";
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    public int maxResultChars() {
        return properties.maxResultChars();
    }
}
