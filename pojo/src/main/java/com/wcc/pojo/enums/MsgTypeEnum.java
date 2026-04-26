package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum MsgTypeEnum implements IEnum<Integer>,BaseEnum<Integer> {

    SYSTEM_NOTICE(1, "系统通知"),
    APPLICANT_TO_RECRUITER(2, "求职者发给招聘者"),
    RECRUITER_TO_APPLICANT(3, "招聘者发给求职者");

    @EnumValue
    private final Integer code;

    private final String name;

    MsgTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public java.lang.Integer getValue() {
        return this.code;
    }
}
