package top.jinhaze.agent.config;

import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AgentConfiguration.class);

    @Bean
    public OpenAIChatModel chatModel(AgentProperties properties) {
        log.info("模型配置已加载：baseUrl={}, model={}, timeout={}, apiKeyConfigured={}, protocol=Chat Completions",
                properties.baseUrl(), properties.model(), properties.timeout(), properties.configured());
        return OpenAIChatModel.builder()
                .apiKey(properties.apiKey())
                .baseUrl(properties.baseUrl())
                .modelName(properties.model())
                .stream(true)
                .generateOptions(GenerateOptions.builder()
                        .executionConfig(ExecutionConfig.builder()
                                .timeout(properties.timeout())
                                .maxAttempts(1)
                                .build())
                        .build())
                .build();
    }
}
