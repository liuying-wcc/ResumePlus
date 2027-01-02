package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 更新简历元信息请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumeUpdateDTO {

    /** 简历名称 */
    private String title;

    /** 模板 ID（切换模板用） */
    private Long templateId;

    /** 目标职位 */
    private String targetJob;

    /** 行业分类 */
    private String industry;

    /** 语言（zh-CN / en-US） */
    private String language;

    /** 当前正式简历版本基线（resume.version，必填） */
    private Long version;
}
