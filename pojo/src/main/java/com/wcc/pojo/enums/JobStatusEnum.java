package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum JobStatusEnum implements IEnum<Integer>,BaseEnum<Integer> {
    EMPLOYED(1,"在职"),
    RESIGNED(2,"离职"),
    OPEN_TO_OPPORTUNITIES(3,"寻找机会");

    @EnumValue
    private final Integer code;

    private final String name;

    JobStatusEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
