package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.SendMsgDTO;
import com.wcc.pojo.entity.MsgInbox;
import com.wcc.pojo.entity.MsgNotice;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.enums.MsgStatusEnum;
import com.wcc.pojo.enums.MsgTypeEnum;
import com.wcc.pojo.enums.NoticeTypeEnum;
import com.wcc.pojo.vo.ConversationVO;
import com.wcc.pojo.vo.MessageVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.server.config.MessageWebSocketHandler;
import com.wcc.server.config.SensitiveWordFilter;
import com.wcc.server.repository.MsgInboxRepository;
import com.wcc.server.repository.MsgNoticeRepository;
import com.wcc.server.repository.SysUserRepository;
import com.wcc.server.service.MsgInboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class MsgInboxServiceImpl implements MsgInboxService {

    private final MsgInboxRepository msgInboxRepository;
    private final MsgNoticeRepository msgNoticeRepository;
    private final SysUserRepository sysUserRepository;
    private final StringRedisTemplate redis;
    private final SensitiveWordFilter sensitiveWordFilter;

    private static final String UNREAD_KEY_PREFIX = "msg:unread:";
    private static final long UNREAD_TTL_DAYS = 30;

    @Override
    @Transactional
    public Long send(Long userId, SendMsgDTO dto) {
        if (dto.getReceiverId() == null || dto.getText() == null || dto.getText().isBlank()) {
            throw new BaseException("参数不完整", 4001);
        }
        if (dto.getReceiverId().equals(userId)) {
            throw new BaseException("不能给自己发消息", 4001);
        }
        MsgInbox msg = buildMsg(userId, dto.getReceiverId(), MsgTypeEnum.APPLICANT_TO_RECRUITER, dto.getTitle(), dto.getText());
        return insertAndPush(userId, msg);
    }

    @Override
    @Transactional
    public void sendSystemMessage(Long senderId, Long receiverId, String title, String text) {
        if (senderId == null || receiverId == null) {
            return;
        }
        MsgInbox msg = buildMsg(senderId, receiverId, null, title, text);
        insertAndPush(senderId, msg);
    }

    @Override
    public List<ConversationVO> listConversations(Long userId) {
        List<MsgInbox> msgs = msgInboxRepository.lambdaQuery()
                .and(w -> w.eq(MsgInbox::getSenderId, userId)
                        .or()
                        .eq(MsgInbox::getReceiverId, userId))
                .orderByDesc(MsgInbox::getCreateTime)
                .list();

        Map<String, MsgInbox> latestByCid = new LinkedHashMap<>();
        Map<String, Integer> unreadByCid = new HashMap<>();
        Map<Long, String> nameCache = new HashMap<>();

        for (MsgInbox m : msgs) {
            latestByCid.putIfAbsent(m.getConversationId(), m);
            // 未读数：我是收件人且未读
            if (m.getReceiverId().equals(userId) && m.getIsRead() == 0) {
                unreadByCid.merge(m.getConversationId(), 1, Integer::sum);
            }
        }

        List<ConversationVO> result = new ArrayList<>();
        for (Map.Entry<String, MsgInbox> e : latestByCid.entrySet()) {
            MsgInbox last = e.getValue();
            Long otherUserId = last.getSenderId().equals(userId)
                    ? last.getReceiverId() : last.getSenderId();
            String otherName = nameCache.computeIfAbsent(otherUserId, this::loadUserName);
            result.add(ConversationVO.builder()
                    .conversationId(e.getKey())
                    .otherUserId(otherUserId)
                    .otherUserName(otherName)
                    .lastMessage(last.getContent())
                    .lastTime(last.getCreateTime())
                    .unreadCount(unreadByCid.getOrDefault(e.getKey(), 0))
                    .build());
        }
        return result;
    }

    @Override
    public PageResult<MessageVO> listMessages(Long userId, String conversationId, int page, int size) {
        // 校验会话属于当前用户
        Long cidCount = msgInboxRepository.lambdaQuery()
                .eq(MsgInbox::getConversationId, conversationId)
                .and(w -> w.eq(MsgInbox::getSenderId, userId)
                        .or()
                        .eq(MsgInbox::getReceiverId, userId))
                .count();
        if (cidCount == null || cidCount == 0) {
            throw new BaseException("会话不存在", 404);
        }

        IPage<MsgInbox> msgPage = msgInboxRepository.lambdaQuery()
                .eq(MsgInbox::getConversationId, conversationId)
                .orderByDesc(MsgInbox::getCreateTime)
                .page(new Page<>(page, size));

        Map<Long, String> nameCache = new HashMap<>();
        List<MessageVO> voList = msgPage.getRecords().stream()
                .map(m -> toVO(m, nameCache))
                .toList();
        return PageResult.of(msgPage, voList);
    }

    @Override
    public void markRead(Long userId, String conversationId) {
        List<MsgInbox> unread = msgInboxRepository.lambdaQuery()
                .eq(MsgInbox::getConversationId, conversationId)
                .eq(MsgInbox::getReceiverId, userId)
                .eq(MsgInbox::getIsRead, (byte) 0)
                .list();
        if (unread.isEmpty()) {
            return;
        }
        for (MsgInbox m : unread) {
            m.setIsRead((byte) 1);
            msgInboxRepository.updateById(m);
        }
        refreshUnread(userId);
    }

    @Override
    public int unreadCount(Long userId) {
        String key = UNREAD_KEY_PREFIX + userId;
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return Integer.parseInt(cached);
        }
        Long count = msgInboxRepository.lambdaQuery()
                .eq(MsgInbox::getReceiverId, userId)
                .eq(MsgInbox::getIsRead, (byte) 0)
                .count();
        int unread = count == null ? 0 : count.intValue();
        redis.opsForValue().set(key, String.valueOf(unread), UNREAD_TTL_DAYS, TimeUnit.DAYS);
        return unread;
    }

    // ==================== 内部方法 ====================

    private MsgInbox buildMsg(Long senderId, Long receiverId, MsgTypeEnum typeOverride,
                              String title, String text) {
        MsgTypeEnum msgType = typeOverride;
        if (msgType == null) {
            msgType = determineMsgType(senderId);
        }
        return MsgInbox.builder()
                .conversationId(conversationId(senderId, receiverId))
                .msgType(msgType)
                .senderId(senderId)
                .receiverId(receiverId)
                .title(title)
                .content(sensitiveWordFilter.filter(text))
                .isRead((byte) 0)
                .msgStatus(MsgStatusEnum.NORMAL)
                .createTime(LocalDateTime.now())
                .createUser(senderId)
                .isDeleted((byte) 0)
                .build();
    }

    private Long insertAndPush(Long senderId, MsgInbox msg) {
        msgInboxRepository.save(msg);
        incrementUnread(msg.getReceiverId());

        // WebSocket 实时推送
        String payload = "{"
                + "\"type\":\"NEW_MESSAGE\","
                + "\"senderId\":" + msg.getSenderId() + ","
                + "\"conversationId\":\"" + msg.getConversationId() + "\","
                + "\"unreadCount\":" + unreadCount(msg.getReceiverId())
                + "}";
        MessageWebSocketHandler.pushToUser(msg.getReceiverId(), payload);
        return msg.getId();
    }

    /** 发送方角色 → 消息类型 */
    private MsgTypeEnum determineMsgType(Long senderId) {
        SysUser user = sysUserRepository.getById(senderId);
        if (user == null) {
            return MsgTypeEnum.SYSTEM_NOTICE;
        }
        Integer code = user.getUserType().getCode();
        if (code == 1) {
            return MsgTypeEnum.APPLICANT_TO_RECRUITER;
        }
        if (code == 2) {
            return MsgTypeEnum.RECRUITER_TO_APPLICANT;
        }
        return MsgTypeEnum.SYSTEM_NOTICE;
    }

    /** 会话 ID：min_max 排序对，保证双向一致 */
    private String conversationId(Long a, Long b) {
        long min = Math.min(a, b);
        long max = Math.max(a, b);
        return min + "_" + max;
    }

    private void incrementUnread(Long userId) {
        String key = UNREAD_KEY_PREFIX + userId;
        Long newVal = redis.opsForValue().increment(key);
        // 持久化到 msg_notice（未读汇总）
        MsgNotice notice = findNotice(userId);
        int count = newVal == null ? 1 : newVal.intValue();
        if (notice == null) {
            msgNoticeRepository.save(MsgNotice.builder()
                    .userId(userId)
                    .noticeType(NoticeTypeEnum.BIZ)
                    .unreadCount(count)
                    .updateTime(LocalDateTime.now())
                    .isDeleted((byte) 0)
                    .build());
        } else {
            notice.setUnreadCount(count);
            notice.setUpdateTime(LocalDateTime.now());
            msgNoticeRepository.updateById(notice);
        }
    }

    private void refreshUnread(Long userId) {
        Long count = msgInboxRepository.lambdaQuery()
                .eq(MsgInbox::getReceiverId, userId)
                .eq(MsgInbox::getIsRead, (byte) 0)
                .count();
        int unread = count == null ? 0 : count.intValue();
        redis.opsForValue().set(UNREAD_KEY_PREFIX + userId, String.valueOf(unread),
                UNREAD_TTL_DAYS, TimeUnit.DAYS);
        MsgNotice notice = findNotice(userId);
        if (notice == null) {
            msgNoticeRepository.save(MsgNotice.builder()
                    .userId(userId)
                    .noticeType(NoticeTypeEnum.BIZ)
                    .unreadCount(unread)
                    .updateTime(LocalDateTime.now())
                    .isDeleted((byte) 0)
                    .build());
        } else {
            notice.setUnreadCount(unread);
            notice.setUpdateTime(LocalDateTime.now());
            msgNoticeRepository.updateById(notice);
        }
    }

    private MsgNotice findNotice(Long userId) {
        return msgNoticeRepository.lambdaQuery()
                .eq(MsgNotice::getUserId, userId)
                .one();
    }

    private String loadUserName(Long userId) {
        SysUser user = sysUserRepository.getById(userId);
        return user == null ? "用户" + userId : user.getUserName();
    }

    private MessageVO toVO(MsgInbox m, Map<Long, String> nameCache) {
        return MessageVO.builder()
                .id(m.getId())
                .conversationId(m.getConversationId())
                .msgType(m.getMsgType().getCode())
                .senderId(m.getSenderId())
                .senderName(nameCache.computeIfAbsent(m.getSenderId(), this::loadUserName))
                .receiverId(m.getReceiverId())
                .title(m.getTitle())
                .content(m.getContent())
                .isRead(m.getIsRead() == 1)
                .createTime(m.getCreateTime())
                .build();
    }
}
