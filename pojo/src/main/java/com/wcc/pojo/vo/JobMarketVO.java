package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 职位广场 VO（公开浏览，仅招聘中职位）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobMarketVO {

    private Long id;

    /** 职位名称 */
    private String title;

    /** 企业名称 */
    private String companyName;

    /** 招聘类型 */
    private Integer jobType;

    /** 薪资范围 */
    private String salaryRange;

    /** 城市 */
    private String city;

    /** 经验要求 */
    private String experienceYear;

    /** 学历要求 */
    private String educationLevel;
}
