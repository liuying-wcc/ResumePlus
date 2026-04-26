package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum OrderStatusEnum implements IEnum<Integer>,BaseEnum<Integer> {

    UNPAID(0, "未支付"),
    PAID(1, "已支付"),
    CANCELLED(2, "已取消"),
    REFUNDING(3, "退款中"),
    REFUNDED(4, "已退款");

    @EnumValue
    private final Integer code;

    private final String name;

    OrderStatusEnum(Integer code,String name){
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
