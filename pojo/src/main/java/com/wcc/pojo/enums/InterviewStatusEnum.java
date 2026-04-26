package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum InterviewStatusEnum implements IEnum<Integer>,BaseEnum<Integer> {

    PENDING(0, "待面试"),
    COMPLETED(1, "已完成"),
    CANCELLED(2, "已取消");

    @EnumValue
    private final Integer code;

    private final String name;

    InterviewStatusEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
