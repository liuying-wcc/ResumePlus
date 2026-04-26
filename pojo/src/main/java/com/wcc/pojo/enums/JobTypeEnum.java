package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum JobTypeEnum implements IEnum<Integer>,BaseEnum<Integer> {

    FRESH_GRADUATE(1,"应届生"),
    EXPERIENCED(2,"社招"),
    INTERNSHIP(3,"实习"),
    PART_TIME(4,"兼职"),
    OVERSEAS(5,"海外");

    @EnumValue
    private final Integer code;

    private final String name;

    JobTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
