package com.wcc.server.websocket;

import com.wcc.server.security.JwtUtils;
import com.wcc.server.security.TokenBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 消息 WebSocket 处理器
 * <p>
 * 连接：ws://host/ws/message?token=&lt;JWT&gt;（握手时解析 token 得到 userId，
 * 校验 typ=access 且未进黑名单——登出/改密后用旧 token 无法再建立连接）
 * 服务端主动推送新消息 JSON，客户端发 PING 维持心跳。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class MessageWebSocketHandler extends TextWebSocketHandler {

    /** userId → session（在线会话表） */
    private static final Map<Long, WebSocketSession> SESSIONS = new ConcurrentHashMap<>();

    private final JwtUtils jwtUtils;
    private final TokenBlacklistService tokenBlacklistService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = parseUserId(session);
        if (userId == null) {
            log.warn("WebSocket 连接被拒绝：token 无效");
            try {
                session.close(CloseStatus.NOT_ACCEPTABLE);
            } catch (Exception ignored) {
            }
            return;
        }
        SESSIONS.put(userId, session);
        log.info("WebSocket 已连接: userId={}", userId);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        SESSIONS.entrySet().removeIf(e -> e.getValue().equals(session));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 客户端心跳，无需处理
    }

    /**
     * 向指定用户推送消息（在线则实时送达）
     */
    public static boolean pushToUser(Long userId, String payload) {
        WebSocketSession session = SESSIONS.get(userId);
        if (session != null && session.isOpen()) {
            try {
                session.sendMessage(new TextMessage(payload));
                return true;
            } catch (Exception e) {
                log.warn("WebSocket 推送失败: userId={}", userId, e);
            }
        }
        return false;
    }

    private Long parseUserId(WebSocketSession session) {
        String query = session.getUri().getQuery();
        if (query == null) {
            return null;
        }
        String token = null;
        for (String pair : query.split("&")) {
            if (pair.startsWith("token=")) {
                token = pair.substring(6);
            }
        }
        if (token == null) {
            return null;
        }
        try {
            // Refresh Token 不得用于建立 WS 连接
            if (jwtUtils.isRefreshToken(token)) {
                return null;
            }
            String accessTokenId = jwtUtils.getTokenId(token);
            // 黑名单内的 token（已登出/已改密）拒绝握手
            if (tokenBlacklistService.isBlacklisted(accessTokenId)) {
                log.warn("WebSocket 连接被拒绝：token 已拉黑, accessTokenId={}", accessTokenId);
                return null;
            }
            return jwtUtils.getUserIdFromToken(token);
        } catch (Exception e) {
            return null;
        }
    }
}
