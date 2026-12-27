package com.wcc.pojo.entity;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.UserTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_user")
public class SysUser implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String userName;

    private String passWord;

    private String avatar;

    /** 性别（0未知/1男/2女） */
    private Integer gender;

    /** 出生日期（用于计算年龄） */
    private LocalDate birthDate;

    /** 手机号 */
    private String phone;

    private UserTypeEnum userType;

    private byte status;
    private Integer ownerSlot;

    public boolean isLocalOwner() {
        return Integer.valueOf(1).equals(ownerSlot) && status == 1 && isDeleted == 0
                && userType == UserTypeEnum.JOB_SEEKER;
    }

    private Long createUser;

    private Long updateUser;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private LocalDateTime lastLoginTime;

    private byte isDeleted;

}
