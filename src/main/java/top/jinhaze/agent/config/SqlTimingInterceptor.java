package top.jinhaze.agent.config;

import java.sql.Statement;
import java.util.concurrent.TimeUnit;

import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 记录每次 SQL 的语句与执行耗时；不打印查询结果。
 *
 * <p>MyBatis 自带的日志实现要么打印全部结果集（StdOutImpl），要么无法输出耗时，
 * 因此用拦截器只输出 SQL 和耗时。</p>
 */
@Component
@Intercepts({
        @Signature(type = StatementHandler.class, method = "query", args = {Statement.class, ResultHandler.class}),
        @Signature(type = StatementHandler.class, method = "update", args = {Statement.class})
})
public class SqlTimingInterceptor implements Interceptor {
    private static final Logger log = LoggerFactory.getLogger(SqlTimingInterceptor.class);

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        String sql = compact(((StatementHandler) invocation.getTarget()).getBoundSql().getSql());
        long startedAt = System.nanoTime();
        try {
            return invocation.proceed();
        } finally {
            log.info("SQL 执行：elapsedMs={}ms, sql={}",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt), sql);
        }
    }

    /** 合并换行与多余空白，保证单行输出。 */
    private static String compact(String sql) {
        return sql == null ? "" : sql.replaceAll("\\s+", " ").trim();
    }
}
