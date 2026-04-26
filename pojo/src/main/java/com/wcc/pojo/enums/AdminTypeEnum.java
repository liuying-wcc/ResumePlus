package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum AdminTypeEnum implements BaseEnum<Integer>, IEnum<Integer> {

    SupperAdmin(1,"超级管理员");

    @EnumValue
    private final Integer code;

    private final String name;

    AdminTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }


    @Override
    public Integer getValue() {
        return this.code;
    }
}
