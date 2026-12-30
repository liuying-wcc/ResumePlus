package com.wcc.pojo.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import lombok.Getter;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 正式简历与基础简历统一模块类型枚举（路线 B 九大标准模块 + 自定义模块）。
 */
@Getter
public enum ModuleTypeEnum implements IEnum<Integer>, BaseEnum<Integer> {
    BASIC(1, "基本信息", 0),
    SUMMARY(9, "个人总结", 1),
    EDU(3, "教育经历", 2),
    WORK(2, "工作经历", 3),
    INTERN(10, "实习经历", 4),
    PROJECT(4, "项目经历", 5),
    OPENSOURCE(11, "开源贡献", 6),
    SKILL(5, "专业技能", 7),
    HONORS(8, "荣誉与证书", 8),
    CUSTOM(6, "自定义模块", 9);

    @EnumValue
    private final Integer code;

    private final String name;

    /** 默认展示顺序（基本信息固定首位 0，正文模块按 1..9 排布）。 */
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

    /** 返回全部正文模块编号（不含基本信息 BASIC），按默认展示顺序排列。 */
    public static List<Integer> contentModuleCodes() {
        return Arrays.stream(values())
                .filter(type -> type != BASIC)
                .sorted(Comparator.comparingInt(ModuleTypeEnum::getDefaultSortOrder))
                .map(ModuleTypeEnum::getCode)
                .toList();
    }
}
