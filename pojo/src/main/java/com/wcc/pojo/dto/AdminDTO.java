package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 管理员创建/更新请求体（仅超级管理员可操作）
 */
@Data
public class AdminDTO implements Serializable {

    /** 登录名（创建必填） */
    private String username;

    /** 密码（创建必填；更新时留空表示不重置） */
    private String password;

    /** 显示名（可选，默认取 username） */
    private String realName;

    /** 管理员职能（0超级/1运营/2审核/3数据分析师） */
    private Integer adminType;
}
