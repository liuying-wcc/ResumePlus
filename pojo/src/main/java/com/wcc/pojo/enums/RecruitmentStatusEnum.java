package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum RecruitmentStatusEnum implements IEnum<Integer>,BaseEnum<Integer> {
    OFF_SHELF(0, "下架"),
    RECRUITING(1, "招聘中"),
    PAUSED(2, "暂停");

    @EnumValue
    private final Integer code;

    private final String name;

    RecruitmentStatusEnum(Integer code, String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
