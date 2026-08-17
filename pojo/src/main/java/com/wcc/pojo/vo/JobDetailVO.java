package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 职位详情 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobDetailVO {

    private Long id;

    /** 职位名称 */
    private String title;

    /** 职能分类 */
    private String category;

    /** 招聘类型 */
    private Integer jobType;

    /** 薪资范围 */
    private String salaryRange;

    /** 工作城市 */
    private String city;

    /** 工作经验要求 */
    private String experienceYear;

    /** 学历要求 */
    private String educationLevel;

    /** 职位描述 */
    private String description;

    /** 任职要求 */
    private String requirement;

    /** 职位状态（0下架/1招聘中/2暂停） */
    private Integer status;

    /** 所属企业名称 */
    private String companyName;

    /** 是否 AI 润色过 */
    private Boolean isAiOptimized;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
