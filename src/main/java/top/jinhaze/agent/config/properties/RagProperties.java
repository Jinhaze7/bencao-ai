package top.jinhaze.agent.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("rag")
public record RagProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("1024") int dimensions,
        @DefaultValue("") String apiKey,
        @DefaultValue("https://dashscope.aliyuncs.com/compatible-mode/v1") String baseUrl,
        @DefaultValue("text-embedding-v3") String embeddingModel,
        @DefaultValue("30s") Duration timeout,
        @DefaultValue("800") int chunkSize,
        @DefaultValue("120") int chunkOverlap,
        @DefaultValue("5") int topK,
        @DefaultValue("0.35") double minScore,
        @DefaultValue("6000") int maxContextChars) {
    public RagProperties {
        if (dimensions < 1 || dimensions > 2000 || baseUrl == null || baseUrl.isBlank()
                || embeddingModel == null || embeddingModel.isBlank()
                || timeout == null || timeout.isNegative() || timeout.isZero()
                || chunkSize < 100 || chunkSize > 4000 || chunkOverlap < 0 || chunkOverlap >= chunkSize
                || topK < 1 || topK > 20 || !Double.isFinite(minScore) || minScore < -1 || minScore > 1
                || maxContextChars < chunkSize || maxContextChars > 32000) {
            throw new IllegalArgumentException("RAG 配置无效，请检查分块、召回、超时和上下文参数");
        }
    }
}
