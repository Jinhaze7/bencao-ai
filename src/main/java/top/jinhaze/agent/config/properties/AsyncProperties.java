package top.jinhaze.agent.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 聊天相关异步任务的并发上限，防止虚拟线程执行器在突发流量下打满上游模型。 */
@ConfigurationProperties("app.async")
public record AsyncProperties(
        @DefaultValue("32") int chatStreamMaxConcurrent,
        @DefaultValue("4") int conversationTitleMaxConcurrent) {
    public AsyncProperties {
        if (chatStreamMaxConcurrent < 1 || conversationTitleMaxConcurrent < 1) {
            throw new IllegalArgumentException("app.async 并发上限必须大于 0");
        }
    }
}
