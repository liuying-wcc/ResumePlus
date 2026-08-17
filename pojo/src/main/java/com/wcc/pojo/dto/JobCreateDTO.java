package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发布职位请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobCreateDTO {

    /** 职位名称 */
    private String title;

    /** 职能分类 */
    private String category;

    /** 招聘类型（1校招/2社招/3实习/4兼职/5海外） */
    private Integer jobType;

    /** 薪资范围（如：15k-25k） */
    private String salaryRange;

    /** 工作城市 */
    private String city;

    /** 工作经验要求 */
    private String experienceYear;

    /** 学历要求 */
    private String educationLevel;

    /** 职位描述（JD 原文） */
    private String description;

    /** 任职要求 */
    private String requirement;
}
