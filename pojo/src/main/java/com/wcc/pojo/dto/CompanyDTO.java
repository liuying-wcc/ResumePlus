package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 企业信息请求体（草稿保存 + 提交认证共用）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompanyDTO {

    /** 企业全称 */
    private String companyName;

    /** 企业 Logo URL */
    private String logo;

    /** 营业执照图片 URL */
    private String licenseImg;

    /** 所属行业 */
    private String industry;

    /** 公司规模 */
    private String companyScale;

    /** 企业性质 */
    private String companyType;

    /** 公司介绍 */
    private String intro;

    /** 招聘者在公司的职位（存 recruiter 表） */
    private String position;

    /** 工作联系电话（存 recruiter 表） */
    private String contactPhone;
}
