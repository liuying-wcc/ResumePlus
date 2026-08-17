package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 生成分享链接返回 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShareVO {

    /** 分享码 */
    private String shareCode;

    /** 分享 URL（前端路由 /share/{code}） */
    private String url;

    /** 过期时间 */
    private LocalDateTime expireTime;
}
