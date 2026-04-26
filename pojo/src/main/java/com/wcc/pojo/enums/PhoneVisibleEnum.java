package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum PhoneVisibleEnum implements IEnum<Integer>,BaseEnum<Integer> {

    HIDDEN(0, "隐藏"),
    CERTIFIED_ENTERPRISE(1, "仅认证企业"),
    EVERYONE(2, "所有人");

    @EnumValue
    private final Integer code;

    private final String name;

    PhoneVisibleEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }

}
