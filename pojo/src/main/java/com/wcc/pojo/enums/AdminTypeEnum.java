package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

/**
 * 管理员职能类型（sys_admin.admin_type）
 */
@Getter
public enum AdminTypeEnum implements BaseEnum<Integer>, IEnum<Integer> {

    /** 超级管理员：全部权限 + 管理子管理员 */
    SUPER(0, "超级管理员"),

    /** 内容运营：模板 / 字典 / 用户管理 */
    OPERATION(1, "内容运营"),

    /** 审核专员：企业审核 / 职位管理 */
    REVIEWER(2, "审核专员"),

    /** 数据分析师：仅查看仪表盘 */
    ANALYST(3, "数据分析师");

    @EnumValue
    private final Integer code;

    private final String name;

    AdminTypeEnum(Integer code, String name) {
        this.code = code;
        this.name = name;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }

    /** 按 code 查找，找不到返回 null */
    public static AdminTypeEnum fromCode(Integer code) {
        if (code == null) return null;
        for (AdminTypeEnum e : values()) {
            if (e.code.equals(code)) return e;
        }
        return null;
    }
}
