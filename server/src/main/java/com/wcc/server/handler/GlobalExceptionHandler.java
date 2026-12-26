package com.wcc.server.handler;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.common.result.Result;
import com.wcc.server.client.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 1. 请求协议与解析
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ServletRequestBindingException.class})
    public ResponseEntity<Result<?>> handleRequest(Exception e) {
        return failure(ErrorCode.INVALID_ARGUMENT);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<?>> handleMethod(Exception e) { return failure(ErrorCode.METHOD_NOT_ALLOWED); }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<?>> handleMedia(Exception e) { return failure(ErrorCode.UNSUPPORTED_MEDIA); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<?>> handleUpload(Exception e) { return failure(ErrorCode.PAYLOAD_TOO_LARGE); }

    // 2. 参数校验
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<?>> handleValidation(BindException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error ->
                fields.putIfAbsent(error.getField(), error.getDefaultMessage() == null ? "参数不正确" : error.getDefaultMessage()));
        return failure(ErrorCode.INVALID_ARGUMENT, "请求参数不正确", Map.of("fields", fields));
    }

    // 3. 可预期业务异常（5xx 保留安全提示与堆栈）
    @ExceptionHandler(AiServiceException.class)
    public ResponseEntity<Result<?>> handleAiException(AiServiceException e) {
        return failure(e.getErrorCode(), e.getMessage(), Map.of("aiCode", e.getAiCode()));
    }

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Result<?>> handleBusinessException(BaseException e) {
        ErrorCode error = e.getErrorCode();
        if (error.getHttpStatus() >= 500) {
            log.error("服务异常：", e);
            return failure(error, error.getMessage(), null);
        }
        log.warn("业务异常 code={}: {}", error.getCode(), e.getMessage());
        return failure(error, e.getMessage(), null);
    }

    // 4. 认证与授权；过滤器链另有独立入口
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Result<?>> handleAuthentication(Exception e) { return failure(ErrorCode.UNAUTHENTICATED); }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<?>> handleAuthorization(Exception e) { return failure(ErrorCode.FORBIDDEN); }

    // 5. 数据访问与外部依赖
    @ExceptionHandler({DuplicateKeyException.class, OptimisticLockingFailureException.class})
    public ResponseEntity<Result<?>> handleConflict(Exception e) { return failure(ErrorCode.CONFLICT); }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<Result<?>> handleDependency(Exception e) {
        log.error("依赖服务不可用：", e);
        return failure(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<Result<?>> handleTimeout(Exception e) {
        log.error("依赖服务超时：", e);
        return failure(ErrorCode.SERVICE_UNAVAILABLE);
    }

    // 6. 未预期系统异常
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<?>> handleException(Exception e) {
        log.error("未预期系统异常：", e);
        return failure(ErrorCode.SYSTEM_ERROR);
    }

    private ResponseEntity<Result<?>> failure(ErrorCode code) {
        return failure(code, code.getMessage(), null);
    }

    private ResponseEntity<Result<?>> failure(ErrorCode code, String message, Object data) {
        return ResponseEntity.status(code.getHttpStatus()).body(
                Result.builder().code(code.getCode()).message(message).data(data).build());
    }
}
