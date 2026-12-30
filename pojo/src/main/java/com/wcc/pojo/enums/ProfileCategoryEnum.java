package com.wcc.pojo.enums;

import lombok.Getter;

import java.util.Arrays;
import java.util.Optional;

/**
 * 基础简历固定九大素材分类枚举（与正式简历九大标准模块一一对应）。
 */
@Getter
public enum ProfileCategoryEnum {
    INFO("info", "个人信息", true, "", ModuleTypeEnum.BASIC.getCode()),
    SUMMARY("summary", "个人总结", false, "新增个人总结", ModuleTypeEnum.SUMMARY.getCode()),
    EDUCATION("education", "教育经历", false, "新增教育经历", ModuleTypeEnum.EDU.getCode()),
    WORK("work", "工作经历", false, "新增工作经历", ModuleTypeEnum.WORK.getCode()),
    INTERN("intern", "实习经历", false, "新增实习经历", ModuleTypeEnum.INTERN.getCode()),
    PROJECT("project", "项目经历", false, "新增项目经历", ModuleTypeEnum.PROJECT.getCode()),
    SKILLS("skills", "专业技能", false, "新增专业技能", ModuleTypeEnum.SKILL.getCode()),
    HONORS("honors", "荣誉与证书", false, "新增荣誉与证书", ModuleTypeEnum.HONORS.getCode()),
    OPENSOURCE("opensource", "开源贡献", false, "新增开源贡献", ModuleTypeEnum.OPENSOURCE.getCode());

    private final String key;
    private final String label;
    private final boolean singleton;
    private final String addText;
    private final Integer moduleTypeCode;

    ProfileCategoryEnum(String key, String label, boolean singleton, String addText, Integer moduleTypeCode) {
        this.key = key;
        this.label = label;
        this.singleton = singleton;
        this.addText = addText;
        this.moduleTypeCode = moduleTypeCode;
    }

    public static boolean isValid(String key) {
        return fromKey(key).isPresent();
    }

    public static Optional<ProfileCategoryEnum> fromKey(String key) {
        if (key == null) return Optional.empty();
        return Arrays.stream(values()).filter(item -> item.key.equals(key)).findFirst();
    }
}
