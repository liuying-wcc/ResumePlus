package com.wcc.pojo.dto;

/**
 * 面向 AI 服务的目标岗位脱敏上下文契约（物理不含个人备注 notes 字段）。
 */
public record AiJobContextDTO(
        Long jobId,
        String company,
        String title,
        String department,
        String city,
        String salary,
        String description) {}
