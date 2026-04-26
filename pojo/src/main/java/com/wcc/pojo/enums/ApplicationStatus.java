package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum ApplicationStatus implements IEnum<Integer>,BaseEnum<Integer> {

    APPLIED(1, "已投递"),
    SCREENING(2, "筛选中"),
    INTERVIEWING(3, "面试中"),
    OFFERED(4, "已录用"),
    REJECTED(5, "不合适");

    @EnumValue
    private final Integer code;

    private final String name;

    ApplicationStatus(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
