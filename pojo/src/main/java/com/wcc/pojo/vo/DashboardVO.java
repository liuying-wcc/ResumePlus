package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理后台仪表盘统计 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardVO implements Serializable {

    // ==================== 核心 KPI 卡片 ====================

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

    /** 面试邀约数 */
    private Long interviewCount;

    /** 本月新增用户 */
    private Long monthNewUserCount;

    // ==================== 图表 ====================

    /** 近 14 天注册/投递趋势 */
    private List<TrendPoint> trend;

    /** 职位类型分布（校招/社招/实习/兼职/海外） */
    private List<NameValue> jobTypeDist;

    /** 投递状态分布 */
    private List<NameValue> appStatusDist;

    /** 职位城市 TOP */
    private List<NameValue> cityTop;

    // ==================== 最近动态 ====================

    /** 最新注册用户 */
    private List<RecentUser> recentUsers;

    /** 最新投递 */
    private List<RecentApplication> recentApplications;

    // ==================== 嵌套结构 ====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint implements Serializable {
        /** 日期 yyyy-MM-dd */
        private String date;
        /** 当日注册用户数 */
        private long users;
        /** 当日投递数 */
        private long applications;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NameValue implements Serializable {
        private String name;
        private long value;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentUser implements Serializable {
        private Long id;
        private String username;
        private Integer userType;
        private LocalDateTime createTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentApplication implements Serializable {
        private Long id;
        private String username;
        private String jobTitle;
        private String companyName;
        private Integer status;
        private LocalDateTime createTime;
    }
}
