package top.jinhaze.agent;

import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.config.properties.EasyImageProperties;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.config.properties.RagDatabaseProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({AgentProperties.class, EasyImageProperties.class, RagProperties.class, RagDatabaseProperties.class})
public class AgentDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentDemoApplication.class, args);
    }
}
