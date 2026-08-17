package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 新建简历请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumeCreateDTO {

    /** 简历名称（必填） */
    private String title;

    /** 选择的模板 ID（必填） */
    private Long templateId;

    /** 目标职位（选填，AI 诊断用） */
    private String targetJob;

    /** 行业分类（选填） */
    private String industry;
}
