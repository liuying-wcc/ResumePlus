package com.wcc.server.handler;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 处理自定义业务异常
     * <p>code=401（登录态失效）→ 返回 HTTP 401，供前端拦截器统一登出 + 弹窗；其余业务码保持 HTTP 200。
     */
    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Result<?>> handleBusinessException(BaseException e) {
        log.warn("业务异常：{}", e.getMessage());
        Result<?> result = Result.fail(e.getCode(), e.getMessage());
        if (e.getCode() != null && e.getCode() == 401) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(result);
        }
        return ResponseEntity.ok(result);
    }

    /**
     * 处理系统异常（兜底）
     */
    @ExceptionHandler(Exception.class)
    public Result<?> handleException(Exception e) {
        log.error("系统异常：", e); // 打印完整堆栈
        return Result.fail("系统繁忙，请联系管理员");
    }

}
