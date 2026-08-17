package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 公开查询分享数据请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShareQueryDTO {

    /** 分享码（URL 中的 code） */
    private String code;

    /** 访问密码（分享设置了密码时必填） */
    private String password;
}
