package top.jinhaze.agent.common;

import java.util.concurrent.TimeUnit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class ControllerTimingAspect {
    private static final Logger log = LoggerFactory.getLogger(ControllerTimingAspect.class);

    /**
     * 记录方法执行时间；异步响应的后续处理不属于 Controller 方法执行。
     */
    @Around("execution(public * top.jinhaze.agent..*(..)) && "
            + "(@within(org.springframework.web.bind.annotation.RestController) || "
            + "@within(org.springframework.stereotype.Controller))")
    public Object logDuration(ProceedingJoinPoint joinPoint) throws Throwable {
        long startedAt = System.nanoTime();
        String outcome = "success";
        String exceptionType = "none";
        try {
            log.info("Controller 调用开始：method={}", joinPoint.getSignature().toShortString());
            return joinPoint.proceed();
        } catch (Throwable exception) {
            outcome = "failure";
            exceptionType = exception.getClass().getSimpleName();
            throw exception;
        } finally {
            log.info("Controller 调用结束：method={}, outcome={}, elapsedMs={}ms, exceptionType={}",
                    joinPoint.getSignature().toShortString(), outcome,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt), exceptionType);
        }
    }
}
