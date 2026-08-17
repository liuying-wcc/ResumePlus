package com.wcc.pojo.vo;

import com.wcc.pojo.config.PrivilegeConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 套餐 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductVO {

    private Long id;

    private String name;

    /** 适用角色（1求职者/2招聘者） */
    private Integer targetRole;

    private BigDecimal originalPrice;

    private BigDecimal actualPrice;

    private Integer durationDays;

    /** 权益配置 */
    private PrivilegeConfig privilege;
}
