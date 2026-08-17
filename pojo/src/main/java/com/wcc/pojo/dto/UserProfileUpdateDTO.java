package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * 更新个人资料请求体（全量提交）
 */
@Data
public class UserProfileUpdateDTO implements Serializable {

    /** 性别（0未知/1男/2女） */
    private Integer gender;

    /** 出生日期（yyyy-MM-dd，用于计算年龄） */
    private LocalDate birthDate;

    /** 手机号 */
    private String phone;
}
