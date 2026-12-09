package com.wcc.common.exception;

import lombok.Getter;
import com.wcc.common.result.ErrorCode;

@Getter
public class BaseException extends RuntimeException{

    private final ErrorCode errorCode;

    public BaseException(ErrorCode errorCode) { this(errorCode, errorCode.getMessage()); }

    public BaseException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public Integer getCode() { return errorCode.getCode(); }

}
