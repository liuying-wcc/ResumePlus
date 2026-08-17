package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 下单请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrderDTO {

    /** 套餐 ID */
    private Long productId;

    /** 支付方式（1支付宝/2微信/3银行卡） */
    private Integer payType;
}
