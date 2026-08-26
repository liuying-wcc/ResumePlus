package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 管理员视图（管理后台「管理员管理」）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminVO implements Serializable {

    /** sys_admin.id */
    private Long id;

    /** sys_user.id */
    private Long userId;

    /** 登录名 */
    private String username;

    /** 显示名 */
    private String realName;

    /** 管理员职能（0超级/1运营/2审核/3数据分析师） */
    private Integer adminType;

    /** 创建时间（sys_user.create_time） */
    private LocalDateTime createTime;
}
