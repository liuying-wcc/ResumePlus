package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum VipPrivilegeEnum implements IEnum<Integer>,BaseEnum<Integer> {

    VIP(1,"普通会员"),
    SUPERVIP(2,"超级会员");

    @EnumValue
    private Integer code;

    private String name;

    VipPrivilegeEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
