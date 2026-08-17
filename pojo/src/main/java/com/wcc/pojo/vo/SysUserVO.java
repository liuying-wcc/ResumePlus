package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户管理列表 VO（管理员）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SysUserVO {

    private Long id;

    private String userName;

    /** 用户类型（1求职者/2招聘者/3管理员） */
    private Integer userType;

    /** 状态（0冻结/1启用） */
    private Integer status;

    private LocalDateTime createTime;
}
