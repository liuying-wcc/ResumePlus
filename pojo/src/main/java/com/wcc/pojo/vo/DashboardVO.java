package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理后台仪表盘统计 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardVO {

    /** 总用户数 */
    private Long userCount;

    /** 求职者数 */
    private Long applicantCount;

    /** 招聘者数 */
    private Long recruiterCount;

    /** 企业数 */
    private Long companyCount;

    /** 待审核企业数 */
    private Long pendingCompanyCount;

    /** 职位数 */
    private Long jobCount;

    /** 投递数 */
    private Long applicationCount;
}
