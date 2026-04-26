package com.wcc.common.exception;

import lombok.Getter;

@Getter
public class BaseException extends RuntimeException{

    private Integer code;

    BaseException(){

    }

    BaseException(String msg,Integer code){
        super(msg);
        this.code = code;
    }

    BaseException(String msg){
        super(msg);
        this.code = 500;
    }

}
