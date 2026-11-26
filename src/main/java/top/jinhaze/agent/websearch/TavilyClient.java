package top.jinhaze.agent.websearch;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import top.jinhaze.agent.config.properties.TavilyProperties;

/** Thin client for the Tavily Search REST endpoint. */
@Component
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
            return new SearchResponse(answer, List.copyOf(parsed));
        } catch (Exception exception) {
            throw new IllegalStateException("联网搜索请求失败，请稍后重试");
        }
    }

    public int maxResultChars() {
        return properties.maxResultChars();
    }
}
