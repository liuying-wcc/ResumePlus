package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * 个人资料视图（个人中心页展示）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileVO implements Serializable {

    /** 用户 ID */
    private Long userId;

    /** 用户名 */
    private String userName;

    /** 头像 URL */
    private String avatar;

    /** 用户类型（1=求职者, 2=招聘者, 3=管理员） */
    private Integer userType;

    /** 性别（0未知/1男/2女） */
    private Integer gender;

    /** 出生日期 */
    private LocalDate birthDate;

    /** 手机号 */
    private String phone;
}
