package top.jinhaze.agent.common;

import org.springframework.http.HttpStatus;

/**
 * 业务异常：只承载 HTTP 状态码与用户可见信息，不在抛出点记录日志。
 * 日志统一由 {@link ApiExceptionHandler} 集中输出，避免创建与处理两处重复打印。
 */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
