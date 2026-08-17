package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 会话列表 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationVO {

    /** 会话 ID（min_max 排序对） */
    private String conversationId;

    /** 对方用户 ID */
    private Long otherUserId;

    /** 对方用户名 */
    private String otherUserName;

    /** 最后一条消息内容 */
    private String lastMessage;

    /** 最后消息时间 */
    private LocalDateTime lastTime;

    /** 未读条数 */
    private Integer unreadCount;
}
