package com.wcc.pojo.enums;

import lombok.Getter;

import java.util.Arrays;
import java.util.Optional;

/**
 * 私人岗位求职进度状态枚举（前后端单一事实源）。
 */
@Getter
public enum JobStatusEnum {
    PENDING("pending", "待投递", "info"),
    APPLIED("applied", "已投递", "primary"),
    INTERVIEWING("interviewing", "面试中", "warning"),
    OFFERED("offered", "已录用", "success"),
    REJECTED("rejected", "未通过", "danger");

    private final String value;
    private final String label;
    private final String tagType;

    JobStatusEnum(String value, String label, String tagType) {
        this.value = value;
        this.label = label;
        this.tagType = tagType;
    }

    public static boolean isValid(String value) {
        return fromValue(value).isPresent();
    }

    public static Optional<JobStatusEnum> fromValue(String value) {
        if (value == null) return Optional.empty();
        return Arrays.stream(values()).filter(item -> item.value.equals(value)).findFirst();
    }
}
