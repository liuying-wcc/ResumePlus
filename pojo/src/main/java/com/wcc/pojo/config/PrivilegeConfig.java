package com.wcc.pojo.config;

import lombok.Data;

import java.io.Serializable;

/**
 * 套餐权益配置（对应 sys_product.privilege_json）
 * <p>
 * 下单支付后，按此配置激活 vip_privilege / recruiter_vip_privilege。
 */
@Data
public class PrivilegeConfig implements Serializable {

    /** AI 润色/诊断额度 */
    private Integer aiCredits;

    /** 模板权限（base 基础 / all 全部） */
    private String templateAccess;

    /** 是否支持 Word 导出 */
    private Boolean exportWord;

    /** 简历置顶 */
    private Boolean isTopResume;

    /** 查看竞争力分析 */
    private Boolean viewCompetitor;

    // ==================== 招聘者权益 ====================

    /** 最大可发布职位数 */
    private Integer maxJobCount;

    /** 每日查看简历上限 */
    private Integer dailyResumeLimit;

    /** 是否可查看候选人手机号 */
    private Boolean canViewPhone;
}
