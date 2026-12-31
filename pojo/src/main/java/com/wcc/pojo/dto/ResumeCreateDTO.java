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

    /** 简历名称（必填，1~100 字符） */
    private String title;

    /** 选择的模板 ID（必填） */
    private Long templateId;

    /** 可选关联岗位 ID（需为在用岗位） */
    private Long jobId;

    /** 求职意向（选填） */
    private String targetJob;

    /** 行业分类（选填） */
    private String industry;
}
