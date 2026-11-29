package top.jinhaze.agent.config;

import com.alibaba.druid.spring.boot3.autoconfigure.DruidDataSourceBuilder;
import javax.sql.DataSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** PostgreSQL/pgvector 专用数据源：仅存向量，元数据仍在 MySQL。池参数由 spring.datasource.rag 统一配置。 */
@Configuration
public class RagDataSourceConfiguration {

    @Bean(name = "ragDataSource")
    @ConfigurationProperties("spring.datasource.rag")
    public DataSource ragDataSource() {
        return DruidDataSourceBuilder.create().build();
    }
}
