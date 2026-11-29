package top.jinhaze.agent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import top.jinhaze.agent.config.properties.AsyncProperties;

@Configuration
@EnableAsync
@EnableScheduling
public class ChatAsyncConfiguration implements WebMvcConfigurer {
    private final AsyncProperties async;

    public ChatAsyncConfiguration(AsyncProperties async) {
        this.async = async;
    }

    @Bean(destroyMethod = "close")
    public SimpleAsyncTaskExecutor chatStreamExecutor() {
        var executor = new SimpleAsyncTaskExecutor("chat-stream-");
        executor.setVirtualThreads(true);
        executor.setConcurrencyLimit(async.chatStreamMaxConcurrent());
        executor.setTaskTerminationTimeout(5_000);
        return executor;
    }

    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setTaskExecutor(chatStreamExecutor());
        // 模型调用由 agent.timeout 控制，避免 MVC 默认的 30 秒超时截断回答。
        configurer.setDefaultTimeout(0);
    }

    @Bean(destroyMethod = "close")
    public SimpleAsyncTaskExecutor conversationTitleExecutor() {
        var executor = new SimpleAsyncTaskExecutor("conversation-title-");
        executor.setVirtualThreads(true);
        executor.setConcurrencyLimit(async.conversationTitleMaxConcurrent());
        executor.setTaskTerminationTimeout(5_000);
        executor.setTaskDecorator(new MdcTaskDecorator());
        return executor;
    }
}
