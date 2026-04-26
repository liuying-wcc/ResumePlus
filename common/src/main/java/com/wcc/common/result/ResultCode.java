package com.wcc.common.result;

public enum ResultCode {

    SUCCESS(200,"操作成功"),
    FAIL(500,"操作失败"),
    UNAHTHORIZED(401,"未授权"),
    NOT_FOUND(404,"资源不存在"),
    SYSTEM_ERROR(501,"系统异常");


    private final Integer code;
    private final String message;

    ResultCode(Integer code,String message){
        this.code = code;
        this.message = message;
    }

}
