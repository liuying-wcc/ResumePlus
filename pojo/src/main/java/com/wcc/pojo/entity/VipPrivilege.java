package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.VipPrivilegeEnum;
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
@TableName("vip_privilege")
public class VipPrivilege implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long userId;

    private VipPrivilegeEnum level;

    private int aiCredits;

    private String templateAccess;

    private byte exportWord;

    private byte isTopResume;

    private byte viewCompetitor;

    private LocalDateTime expireTime;

    private byte isDeleted;

}
