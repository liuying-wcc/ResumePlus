package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.PackageTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("recruiter_vip_privilege")
public class RecruiterVipPrivilege implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long userId;

    private PackageTypeEnum packageType;

    private int maxJobCount;

    private int dailyResumeLimit;

    private byte canViewPhone;

    private int subAccountLimit;

    private int refreshCount;

    private LocalDateTime expireTime;

    private byte isDeleted;

}
