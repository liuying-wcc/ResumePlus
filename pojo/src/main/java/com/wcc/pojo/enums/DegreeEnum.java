package com.wcc.pojo.enums;

import lombok.Getter;

/**
 * 教育经历学历枚举（单一后端源，经 GET /common/enums/degrees 按需拉取并缓存于 Redis）。
 */
@Getter
public enum DegreeEnum {
    SECONDARY("secondary", "中专"),
    HIGH_SCHOOL("high_school", "高中"),
    COLLEGE("college", "大专"),
    BACHELOR("bachelor", "本科"),
    MASTER("master", "硕士"),
    DOCTOR("doctor", "博士"),
    MBA("mba", "MBA");

    private final String code;
    private final String label;

    DegreeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
