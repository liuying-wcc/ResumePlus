package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum NoticeTypeEnum implements IEnum<Integer>,BaseEnum<Integer> {

    SYSTEM(1, "系统通知"),
    BIZ(2, "求职者发给招聘者"),
    CHAT(3, "招聘者发给求职者");

    @EnumValue
    private final Integer code;

    private final String name;

    NoticeTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public java.lang.Integer getValue() {
        return this.code;
    }

}
