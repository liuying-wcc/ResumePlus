package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.wcc.pojo.config.PrivilegeConfig;
import com.wcc.pojo.enums.UserTypeEnum;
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
@TableName(value = "sys_product", autoResultMap = true)
public class SysProduct implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private UserTypeEnum targetRole;

    private BigDecimal originalPrice;

    private BigDecimal actualPrice;

    private int durationDays;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private PrivilegeConfig privilegeJson;

    private byte status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
