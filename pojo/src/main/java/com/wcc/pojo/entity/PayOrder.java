package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.OrderStatusEnum;
import com.wcc.pojo.enums.PayTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("pay_order")
public class PayOrder implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long userId;

    private byte targetType;

    private String orderNo;

    private Long productId;

    private BigDecimal amount;

    private PayTypeEnum pay_type;

    private OrderStatusEnum status;

    private LocalDateTime payTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
