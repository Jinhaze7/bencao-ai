package top.jinhaze.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.config.properties.AsyncProperties;
import top.jinhaze.agent.config.properties.EasyImageProperties;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.config.properties.TavilyProperties;

@SpringBootApplication
@EnableConfigurationProperties({AgentProperties.class, AsyncProperties.class, EasyImageProperties.class, RagProperties.class, TavilyProperties.class})
public class BencaoAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BencaoAiApplication.class, args);
    }
}
