package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderVO {

    private Long id;

    private String orderNo;

    /** 套餐名称 */
    private String productName;

    private BigDecimal amount;

    /** 支付方式 */
    private Integer payType;

    /** 状态（0未支付/1已支付/2已取消） */
    private Integer status;

    private LocalDateTime payTime;

    private LocalDateTime createTime;
}
