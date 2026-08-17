package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发送站内信请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendMsgDTO {

    /** 接收方用户 ID */
    private Long receiverId;

    /** 消息标题（可选） */
    private String title;

    /** 消息内容 */
    private String text;
}
