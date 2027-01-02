package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.*;
import com.wcc.pojo.dto.*;
import com.wcc.pojo.vo.*;
import com.wcc.pojo.entity.*;
import com.wcc.server.repository.*;
import com.wcc.server.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.wcc.server.client.AiPythonClient;
import com.wcc.server.client.AiServiceException;
import com.wcc.server.config.properties.AiServiceProperties;
import com.wcc.server.sse.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class AiChatServiceImpl implements AiChatService {
    private final ResumeRepository resumes;
    private final ResumeConversations conversations;
    private final ResumeReadService resumeRead;
    private final AiContextReadService aiContext;
    private final AiPythonClient python;
    private final AiServiceProperties config;
    private final ThreadPoolTaskExecutor aiStreamExecutor;
    private final AiSseRelay relay;

    public SseEmitter stream(Long uid, AiChatSendDTO d) {
        if (d.resumeId() == null || d.text() == null || d.text().isBlank() || d.text().length()>1000000
                || d.clientMessageId() == null || !d.clientMessageId().matches("[A-Za-z0-9_-]{1,80}")
                || d.modelCode() == null || !d.modelCode().matches("[A-Z][A-Z0-9_]{0,63}"))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        Resume resume = resumes.getById(d.resumeId());
        if (resume == null || resume.getIsDeleted()!=0 || !uid.equals(resume.getUserId()))
            throw new BaseException(ErrorCode.NOT_FOUND);

        if (d.conversationId()!=null) conversations.check(uid,d.resumeId(),d.conversationId());
        var refs = d.references() == null ? List.<AiReference>of() : d.references();
        if (refs.stream().anyMatch(ref -> ref == null || !ref.valid()
                || ("SUGGESTION".equals(ref.source()) && d.conversationId() == null)))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        boolean allowReadProfile = Boolean.TRUE.equals(d.allowReadProfile());
        AiJobContextDTO job = aiContext.readJobContext(uid, resume.getJobId(), false).orElse(null);
        Map<String, String> basicIntent = job == null ? resumeRead.readBasicIntent(resume.getId()) : Map.of();
        var request = new AiChatStreamDTO(UUID.randomUUID().toString(), d.clientMessageId(), uid.toString(),
                d.resumeId().toString(), Objects.toString(d.conversationId(), null), d.modelCode(), d.text(),
                refs.stream().distinct().toList(), allowReadProfile, job, basicIntent);
        log.info("AI access granted requestId={}", request.requestId());
        return forward(uid, request.requestId(), () -> python.stream(request));
    }

    public SseEmitter resume(Long uid, String id, Long resumeId, Long conversationId, int offset, int thinkingOffset) {
        if (!id.matches("[a-f0-9-]{36}") || thinkingOffset < 0 || offset < 0 || conversationId <= 0 || resumeId <= 0)
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        Resume resume = resumes.getById(resumeId);
        if (resume == null || resume.getIsDeleted()!=0 || !uid.equals(resume.getUserId()))
            throw new BaseException(ErrorCode.NOT_FOUND);
        conversations.check(uid,resumeId,conversationId);
        return forward(uid, id, () -> python.resume(uid, id, resumeId, conversationId, offset, thinkingOffset));
    }

    private SseEmitter forward(Long uid, String id, java.util.function.Supplier<java.io.InputStream> source) {
        var emitter = new SseEmitter(config.getSseTimeout().toMillis());
        var ctx = new AiStreamContext(uid, emitter);
        emitter.onCompletion(ctx::disconnect);
        emitter.onTimeout(ctx::disconnect);
        emitter.onError(e -> ctx.disconnect());
        aiStreamExecutor.execute(() -> {
            try (var stream = source.get()) {
                log.info("AI stream started requestId={}", id);
                relay.relay(ctx, stream);
                log.info("AI stream ended requestId={}", id);
            } catch (Exception ex) {
                log.warn("AI stream failed requestId={} type={}",
                        id, ex.getClass().getSimpleName());
                if (!ctx.finished.get()) {
                    try {
                        var error = ex instanceof AiServiceException ai
                                ? Map.of("code", ai.getAiCode(), "message", ai.getMessage())
                                : Map.of("code", "STREAM_INTERRUPTED", "message", "AI 服务连接中断");
                        emitter.send(SseEmitter.event().name("error").data(error));
                    } catch (Exception ignored) { ctx.disconnect(); }
                }
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    public AiChatStopVO stop(Long uid, AiChatStopDTO d) {
        if (d.requestId() == null || !d.requestId().matches("[a-f0-9-]{36}"))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        return python.stop(d.requestId(), uid);
    }
}
