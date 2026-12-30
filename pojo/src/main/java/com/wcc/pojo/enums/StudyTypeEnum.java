package com.wcc.pojo.enums;

import lombok.Getter;

/**
 * 教育经历学习形式枚举（单一后端源，经 GET /common/enums/study-types 按需拉取并缓存于 Redis）。
 */
@Getter
public enum StudyTypeEnum {
    FULL_TIME("full_time", "全日制"),
    PART_TIME("part_time", "非全日制"),
    SELF_STUDY("self_study", "自学考试"),
    ADULT("adult", "成人教育"),
    EXCHANGE("exchange", "交换／交流");

    private final String code;
    private final String label;

    StudyTypeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
