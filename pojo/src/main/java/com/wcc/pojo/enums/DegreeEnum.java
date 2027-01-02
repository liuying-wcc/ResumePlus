package com.wcc.pojo.enums;

import lombok.Getter;

/**
 * 教育经历学历枚举（单一后端源，经 GET /common/enums/degrees 按需拉取并缓存于 Redis）。
 */
@Getter
public enum DegreeEnum {
    DOCTOR("doctor", "博士"),
    MASTER("master", "硕士"),
    MBA("mba", "MBA"),
    BACHELOR("bachelor", "本科"),
    COLLEGE("college", "大专");

    private final String code;
    private final String label;

    DegreeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
