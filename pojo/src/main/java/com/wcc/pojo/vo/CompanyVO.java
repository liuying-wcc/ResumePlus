package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 企业信息 VO（含认证状态 + 驳回原因）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompanyVO {

    private Long id;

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

    /** 认证状态（0草稿/1认证中/2已认证/3已驳回） */
    private Integer authStatus;

    /** 驳回原因（authStatus=3 时非空） */
    private String rejectReason;

    /** 招聘者在公司的职位 */
    private String position;

    /** 工作联系电话 */
    private String contactPhone;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
