package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.SendMsgDTO;
import com.wcc.pojo.vo.ConversationVO;
import com.wcc.pojo.vo.MessageVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.server.service.MsgInboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 站内信接口（需登录）
 */
@RestController
@RequestMapping("/msg")
@RequiredArgsConstructor
@Slf4j
public class MsgController {

    private final MsgInboxService msgInboxService;

    /**
     * 发送站内信（实时推送接收方）
     */
    @PostMapping("/send")
    public Result<Long> send(@RequestBody SendMsgDTO dto) {
        Long msgId = msgInboxService.send(UserContext.getUserId(), dto);
        log.info("发送站内信: from={}, to={}", UserContext.getUserId(), dto.getReceiverId());
        return Result.ok(msgId);
    }

    /**
     * 我的会话列表
     */
    @GetMapping("/conversations")
    public Result<List<ConversationVO>> conversations() {
        return Result.ok(msgInboxService.listConversations(UserContext.getUserId()));
    }

    /**
     * 会话内消息（最新在前，分页）
     */
    @GetMapping("/conversations/{conversationId}/messages")
    public Result<PageResult<MessageVO>> messages(@PathVariable String conversationId,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return Result.ok(msgInboxService.listMessages(UserContext.getUserId(), conversationId, page, size));
    }

    /**
     * 会话标记已读
     */
    @PutMapping("/conversations/{conversationId}/read")
    public Result<?> markRead(@PathVariable String conversationId) {
        msgInboxService.markRead(UserContext.getUserId(), conversationId);
        return Result.ok(null);
    }

    /**
     * 总未读数（导航红点）
     */
    @GetMapping("/unread")
    public Result<Integer> unread() {
        return Result.ok(msgInboxService.unreadCount(UserContext.getUserId()));
    }
}
