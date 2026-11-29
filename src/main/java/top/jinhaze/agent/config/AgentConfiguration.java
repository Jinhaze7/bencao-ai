package top.jinhaze.agent.config;
import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.config.properties.TavilyProperties;
import top.jinhaze.agent.websearch.WebSearchTools;

@Configuration
@Slf4j
public class AgentConfiguration {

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

    /**
     * Shared toolkit for every per-request ReActAgent. Web search is registered only when a valid
     * Tavily API key is configured, so an unconfigured deployment behaves exactly as before.
     */
    @Bean
    public Toolkit agentToolkit(TavilyProperties tavilyProperties, WebSearchTools webSearchTools) {
        Toolkit toolkit = new Toolkit();
        if (tavilyProperties.configured()) {
            toolkit.registerTool(webSearchTools);
            log.info("联网搜索工具已注册：depth={}, maxResults={}, timeout={}",
                    tavilyProperties.searchDepth(), tavilyProperties.maxResults(), tavilyProperties.timeout());
        } else {
            log.info("联网搜索未启用（未配置有效的 TAVILY_API_KEY）");
        }
        return toolkit;
    }
}
