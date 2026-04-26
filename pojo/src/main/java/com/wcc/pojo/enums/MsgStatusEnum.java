package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum MsgStatusEnum implements IEnum<Integer>,BaseEnum<Integer> {

    NORMAL(0, "正常"),
    WITHDRAWN(1, "撤回"),
    DELETED(2, "删除");

    @EnumValue
    private final Integer code;

    private final String name;

    MsgStatusEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public java.lang.Integer getValue() {
        return this.code;
    }
}
