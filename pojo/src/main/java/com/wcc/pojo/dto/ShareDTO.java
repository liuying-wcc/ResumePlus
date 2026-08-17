package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 生成分享链接请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShareDTO {

    /** 访问密码（可选，不填则公开访问） */
    private String password;

    /** 有效期天数（默认 7 天） */
    private Integer expireDays;
}
