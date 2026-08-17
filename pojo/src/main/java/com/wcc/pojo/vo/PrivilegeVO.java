package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 我的会员权益 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivilegeVO {

    /** 是否会员 */
    private Boolean isVip;

    /** 会员等级 */
    private Integer level;

    /** 套餐类型（招聘者） */
    private Integer packageType;

    /** AI 剩余额度 */
    private Integer aiCredits;

    private String templateAccess;

    private Boolean exportWord;

    private Boolean isTopResume;

    private Boolean viewCompetitor;

    private Integer maxJobCount;

    private Integer dailyResumeLimit;

    private Boolean canViewPhone;

    private LocalDateTime expireTime;
}
