package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 账号资料视图（仅保留用户标识、只读用户名与头像）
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
}
