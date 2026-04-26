package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum PackageTypeEnum implements IEnum<Integer>,BaseEnum<Integer> {

    BASIC(1, "基础版"),
    PROFESSIONAL(2, "专业版"),
    ENTERPRISE(3, "企业版");

    @EnumValue
    private final Integer code;

   private final String name;

    PackageTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }

}
