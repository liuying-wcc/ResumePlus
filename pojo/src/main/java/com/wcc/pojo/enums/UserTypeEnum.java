package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum UserTypeEnum implements BaseEnum<Integer>, IEnum<Integer> {

    JOB_SEEKER(1,"求职者"),
    RECRUITER(2,"招聘者"),
    ADMIN(3,"管理员");

    @EnumValue
    private final Integer code;

    private final String name;

    UserTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
