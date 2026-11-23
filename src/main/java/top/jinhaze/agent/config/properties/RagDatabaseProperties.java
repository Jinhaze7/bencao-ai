package top.jinhaze.agent.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("rag.postgres")
public record RagDatabaseProperties(
        @DefaultValue("jdbc:postgresql://127.0.0.1:5432/scope_rag") String url,
        @DefaultValue("scope_rag") String username,
        @DefaultValue("") String password) {
    public RagDatabaseProperties {
        if (url == null || !url.startsWith("jdbc:postgresql:") || username == null || username.isBlank()) {
            throw new IllegalArgumentException("请配置有效的 RAG PostgreSQL JDBC 地址和用户名");
        }
    }
}
