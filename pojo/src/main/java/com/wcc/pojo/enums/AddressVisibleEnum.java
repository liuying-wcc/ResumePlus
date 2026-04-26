package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum AddressVisibleEnum implements IEnum<Integer>,BaseEnum<Integer> {

    HIDDEN(0, "隐藏"),
    CITY_LEVEL(1, "显示城市"),
    DETAIL_LEVEL(2, "显示详细");

    @EnumValue
    private final Integer code;

    private final String name;

    AddressVisibleEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }

}
