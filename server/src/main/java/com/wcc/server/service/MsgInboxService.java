package com.wcc.server.service;

import com.wcc.pojo.dto.SendMsgDTO;
import com.wcc.pojo.vo.ConversationVO;
import com.wcc.pojo.vo.MessageVO;
import com.wcc.pojo.vo.PageResult;

import java.util.List;

public interface MsgInboxService {

    /**
     * 发送站内信（用户间），并实时推送接收方 + 更新未读
     *
     * @return 消息 ID
     */
    Long send(Long userId, SendMsgDTO dto);

    /**
     * 发送业务通知消息（事件联动，如面试邀约）
     *
     * @param senderId   发送方用户 ID
     * @param receiverId 接收方用户 ID
     */
    void sendSystemMessage(Long senderId, Long receiverId, String title, String text);

    /**
     * 我的会话列表（按会话分组，含最后消息 + 未读数）
     */
    List<ConversationVO> listConversations(Long userId);

    /**
     * 会话内消息列表（分页，最新在前）
     */
    PageResult<MessageVO> listMessages(Long userId, String conversationId, int page, int size);

    /**
     * 会话内消息全部标记已读，并刷新未读计数
     */
    void markRead(Long userId, String conversationId);

    /**
     * 总未读数（Redis 缓存）
     */
    int unreadCount(Long userId);
}
