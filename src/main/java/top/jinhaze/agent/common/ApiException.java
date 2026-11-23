package top.jinhaze.agent.common;

import org.slf4j.Logger;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private static final String LOG_TEXT = "Business exception: status={}, message={}";
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public static ApiException of(Logger log, HttpStatus status, String message) {
        if (status.is5xxServerError()) log.error(LOG_TEXT, status.name(), message);
        else log.warn(LOG_TEXT, status.name(), message);
        return new ApiException(status, message);
    }

    public static ApiException of(Logger log, HttpStatus status, String message, Throwable cause) {
        if (status.is5xxServerError()) log.error(LOG_TEXT, status.name(), message, cause);
        else log.warn(LOG_TEXT, status.name(), message, cause);
        return new ApiException(status, message, cause);
    }

    public HttpStatus status() {
        return status;
    }
}
