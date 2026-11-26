package top.jinhaze.agent;

import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.config.properties.EasyImageProperties;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.config.properties.RagDatabaseProperties;
import top.jinhaze.agent.config.properties.TavilyProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({AgentProperties.class, EasyImageProperties.class, RagProperties.class, RagDatabaseProperties.class, TavilyProperties.class})
public class BencaoAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BencaoAiApplication.class, args);
    }
}
