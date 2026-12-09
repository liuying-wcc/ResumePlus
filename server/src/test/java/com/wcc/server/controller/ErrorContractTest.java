package com.wcc.server.controller;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.*;
import com.wcc.server.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ErrorContractTest {
    final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test void everyBusinessCodeMapsToItsDeclaredStatus() {
        for (ErrorCode code : ErrorCode.values()) {
            var response = handler.handleBusinessException(new BaseException(code));
            assertEquals(code.getHttpStatus(), response.getStatusCode().value());
            assertEquals(code.getCode(), response.getBody().getCode());
        }
    }

    @Test void systemAndDependencyFailuresNeverExposeInternalMessages() {
        for (var code : List.of(ErrorCode.SYSTEM_ERROR, ErrorCode.SERVICE_UNAVAILABLE)) {
            var response = handler.handleBusinessException(new BaseException(code, "jdbc:secret internal path"));
            assertFalse(response.getBody().getMessage().contains("secret"));
        }
        assertEquals(500, handler.handleException(new NullPointerException("secret")).getStatusCode().value());
        assertEquals(503, handler.handleDependency(new DataAccessResourceFailureException("secret")).getStatusCode().value());
        assertEquals(503, handler.handleTimeout(new QueryTimeoutException("secret")).getStatusCode().value());
        assertEquals(409, handler.handleConflict(new DuplicateKeyException("secret")).getStatusCode().value());
    }

    @Test void validationProvidesFieldMessagesWithoutRejectedValues() {
        var binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "password", "secret", false, null, null, "密码格式不正确"));
        var response = handler.handleValidation(new BindException(binding));
        assertEquals(400, response.getStatusCode().value());
        assertEquals(Map.of("fields", Map.of("password", "密码格式不正确")), response.getBody().getData());
    }
}
