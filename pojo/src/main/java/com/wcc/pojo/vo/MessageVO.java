package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 消息 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageVO {

    private Long id;

    private String conversationId;

    /** 消息类型（1系统/2求职者→招聘者/3招聘者→求职者） */
    private Integer msgType;

    private Long senderId;

    private String senderName;

    private Long receiverId;

    private String title;

    private String content;

    /** 是否已读 */
    private Boolean isRead;

    private LocalDateTime createTime;
}
