package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginVO implements Serializable {

    /** JWT Access Token（有效期 2h，日常请求携带） */
    private String token;

    /** JWT Refresh Token（有效期 7 天，仅用于 POST /auth/refresh 换新 token） */
    private String refreshToken;

    /** 用户 ID */
    private Long userId;

    /** 用户名 */
    private String userName;

    /** 头像 URL */
    private String avatar;

    /** 用户类型（1=求职者, 2=招聘者, 3=管理员） */
    private Integer userType;

    /** 管理员职能（仅 userType=3 时返回：0超级/1运营/2审核/3数据分析师） */
    private Integer adminType;
}
