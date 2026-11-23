package top.jinhaze.agent.config;

import com.alibaba.druid.pool.DruidDataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

/** 记录数据源 Bean 的初始化阶段，辅助定位启动时的连接等待。 */
@Component
public class DataSourceStartupLogging implements BeanPostProcessor {
    private static final Logger log = LoggerFactory.getLogger(DataSourceStartupLogging.class);
    private final Map<String, Long> startedAt = new ConcurrentHashMap<>();

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof DruidDataSource dataSource) {
            startedAt.put(beanName, System.nanoTime());
            log.info("DruidDataSource 初始化开始：bean={}, initialSize={}, minIdle={}, maxActive={}",
                    beanName, dataSource.getInitialSize(), dataSource.getMinIdle(), dataSource.getMaxActive());
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        Long start = startedAt.remove(beanName);
        if (start != null) {
            log.info("DruidDataSource 初始化完成：bean={}, elapsedMs={}",
                    beanName, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
        return bean;
    }
}
