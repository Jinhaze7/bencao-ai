package top.jinhaze.agent.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Tavily web-search configuration. Search is only wired into the agent when an API key is set. */
@ConfigurationProperties("tavily")
public record TavilyProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("https://api.tavily.com") String baseUrl,
        @DefaultValue("basic") String searchDepth,
        @DefaultValue("5") int maxResults,
        @DefaultValue("2000") int maxResultChars,
        @DefaultValue("12s") Duration timeout) {

    public TavilyProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("tavily.base-url 不能为空");
        }
        if (!searchDepth.equals("basic") && !searchDepth.equals("advanced")
                && !searchDepth.equals("fast") && !searchDepth.equals("ultra-fast")) {
            throw new IllegalArgumentException("tavily.search-depth 必须是 basic / advanced / fast / ultra-fast");
        }
        if (maxResults < 1 || maxResults > 20) {
            throw new IllegalArgumentException("tavily.max-results 必须在 1 到 20 之间");
        }
        if (maxResultChars < 200 || maxResultChars > 8000) {
            throw new IllegalArgumentException("tavily.max-result-chars 必须在 200 到 8000 之间");
        }
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("tavily.timeout 必须大于 0");
        }
    }

    public boolean configured() {
        return apiKey != null && apiKey.startsWith("tvly-");
    }
}
