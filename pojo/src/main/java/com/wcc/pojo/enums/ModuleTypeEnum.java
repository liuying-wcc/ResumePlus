package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum ModuleTypeEnum implements IEnum<Integer>,BaseEnum<Integer> {
    BASIC(1,"基础信息"),
    WORK(2,"工作实习经历"),
    EDU(3,"教育信息"),
    PROJECT(4,"项目经历"),
    SKILL(5,"专业技能"),
    CUSTOM(6,"自定义区块");

    @EnumValue
    private final Integer code;

    private final String name;

    ModuleTypeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
