package top.jinhaze.agent.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Slf4j
public class ApiExceptionHandler {

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ApiError> handleNotLogin(NotLoginException exception) {
        log.warn("请求未登录或登录已过期：type={}", exception.getType());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error("请先登录，或登录已过期"));
    }

    @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
    public ResponseEntity<ApiError> handleForbidden(Exception exception) {
        log.warn("请求权限不足：type={}", exception.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error("没有操作权限"));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException exception) {
        if (exception.status().is5xxServerError()) {
            log.error("业务异常：status={}, message={}", exception.status().value(), exception.getMessage(), exception);
        } else {
            log.warn("业务异常：status={}, message={}", exception.status().value(), exception.getMessage());
        }
        return ResponseEntity.status(exception.status()).body(error(exception.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiError> handleDataAccess(DataAccessException exception) {
        log.error("数据服务访问失败", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(error("数据服务暂时不可用，请稍后重试"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .findFirst().map(error -> error.getDefaultMessage()).orElse("请求参数不正确");
        log.warn("请求参数校验失败：message={}", message);
        return ResponseEntity.badRequest().body(error(message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleJson(HttpMessageNotReadableException exception) {
        log.warn("请求体 JSON 格式或字段类型不正确");
        return ResponseEntity.badRequest().body(error("请求体必须是有效的 JSON，且字段类型正确。"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleUploadSize(MaxUploadSizeExceededException exception) {
        log.warn("上传文件超过大小限制");
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(error("图片不能超过 10 MB"));
    }

    @ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class})
    public ResponseEntity<ApiError> handleMultipart(Exception exception) {
        log.warn("图片上传请求格式不正确：type={}", exception.getClass().getSimpleName());
        return ResponseEntity.badRequest().body(error("请使用 file 字段上传有效的文件"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException exception) {
        log.warn("请求的接口不存在：path={}", exception.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error("接口不存在"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
        log.warn("请求方法不支持：method={}", exception.getMethod());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(error("请求方法不支持"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        log.warn("请求参数类型不匹配：name={}, value={}", exception.getName(), exception.getValue());
        return ResponseEntity.badRequest().body(error("请求参数类型不匹配"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception exception) {
        log.error("未处理的异常", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error("服务器内部错误"));
    }

    private static ApiError error(String message) {
        return new ApiError(message, MDC.get(TraceIdFilter.MDC_KEY));
    }

    public record ApiError(String message, String traceId) {}
}
