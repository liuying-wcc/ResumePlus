package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

/**
 * 企业认证状态（company.auth_status）
 */
@Getter
public enum CompanyAuthStatusEnum implements IEnum<Integer>, BaseEnum<Integer> {

    /** 未认证/草稿（保存草稿） */
    DRAFT(0, "未认证"),
    /** 认证中（已提交，等待审核） */
    REVIEWING(1, "认证中"),
    /** 已认证（审核通过，可发布职位） */
    APPROVED(2, "已认证"),
    /** 已驳回（携带驳回原因，可修改后重新提交） */
    REJECTED(3, "已驳回");

    @EnumValue
    private final Integer code;

    private final String name;

    CompanyAuthStatusEnum(Integer code, String name) {
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
