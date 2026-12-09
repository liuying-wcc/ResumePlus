package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

@Getter
public enum ModuleTypeEnum implements IEnum<Integer>, BaseEnum<Integer> {
    BASIC(1, "基础信息", 1),
    WORK(2, "工作实习经历", 2),
    EDU(3, "教育信息", 3),
    PROJECT(4, "项目经历", 4),
    SKILL(5, "专业技能", 5),
    CUSTOM(6, "自定义模块", 6),
    // 7 曾用于已移除的旧模块，保留编号避免旧数据被解释为奖项。
    HONORS(8, "荣誉奖项", 7);

    @EnumValue
    private final Integer code;

    private final String name;

    /** 模块首次保存时使用的默认展示顺序，与模块编号独立。 */
    private final Integer defaultSortOrder;

    ModuleTypeEnum(Integer code, String name, Integer defaultSortOrder) {
        this.code = code;
        this.name = name;
        this.defaultSortOrder = defaultSortOrder;
    }

    @Override
    public Integer getValue() {
        return this.code;
    }
}
