package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@EnableScheduling
@RequiredArgsConstructor
public class ResumeConversations {
    private final JdbcTemplate db;
    private final ResumeReadService reads;

    @Transactional
    public void bind(ResumeReadService.Query q, Long conversationId) {
        reads.lockResume(q.resumeId(),q.userId());
        // 与删除互斥，同一会话只能绑定一次，重试不能改变所属简历。
        if (db.queryForList("""
                SELECT c.id FROM ai_conversation c JOIN ai_run r ON r.conversation_id=c.id AND r.user_id=c.user_id
                WHERE c.id=? AND c.user_id=? AND c.is_deleted=0 AND r.request_id=?
                AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6) FOR UPDATE
                """,Long.class,conversationId,q.userId(),q.requestId()).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
        db.update("""
                INSERT INTO resume_ai_conversation(conversation_id,resume_id,user_id) VALUES(?,?,?)
                ON DUPLICATE KEY UPDATE conversation_id=conversation_id
                """,conversationId,q.resumeId(),q.userId());
        check(q.userId(),q.resumeId(),conversationId);
    }

    public void check(Long uid,Long resumeId,Long conversationId) {
        if (db.queryForList("""
                SELECT b.conversation_id FROM resume_ai_conversation b
                JOIN ai_conversation c ON c.id=b.conversation_id AND c.user_id=b.user_id
                WHERE b.user_id=? AND b.resume_id=? AND b.conversation_id=? AND c.is_deleted=0 FOR SHARE
                """,Long.class,uid,resumeId,conversationId).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
    }

    public List<Long> ids(Long uid,Long resumeId) {
        return db.queryForList("SELECT conversation_id FROM resume_ai_conversation WHERE user_id=? AND resume_id=?",
                Long.class,uid,resumeId);
    }

    @Transactional
    public void remove(Long uid,Long resumeId,Long conversationId) {
        db.update("DELETE FROM resume_ai_suggestion WHERE user_id=? AND resume_id=? AND conversation_id=?",uid,resumeId,conversationId);
        db.update("DELETE FROM resume_ai_conversation WHERE user_id=? AND resume_id=? AND conversation_id=?",uid,resumeId,conversationId);
    }

    public void clear(Long resumeId, Long uid) {
        db.update("DELETE FROM resume_ai_suggestion WHERE resume_id=? AND user_id=?",resumeId,uid);
        db.update("DELETE FROM resume_ai_conversation WHERE resume_id=? AND user_id=?",resumeId,uid);
    }

    // 在删除最新一批的最后一条前必须先清除旧批。后台清理和用户操作共用此条件。
    void prune(Long conversationId) {
        db.update("""
            DELETE s FROM resume_ai_suggestion s
            JOIN ai_run r ON r.request_id=s.request_id AND r.user_id=s.user_id AND r.conversation_id=s.conversation_id
            JOIN resume_ai_suggestion newer ON newer.conversation_id=s.conversation_id
                AND newer.resume_id=s.resume_id AND newer.user_id=s.user_id
            JOIN ai_run n ON n.request_id=newer.request_id AND n.status='SUCCEEDED' AND n.id>r.id
                AND n.user_id=newer.user_id AND n.conversation_id=newer.conversation_id
            WHERE r.status='SUCCEEDED' AND (? IS NULL OR s.conversation_id=?)
            """,conversationId,conversationId);
    }

    @Scheduled(fixedDelay=60000,initialDelay=60000)
    @Transactional
    public void cleanup() {
        prune(null);
        db.update("""
            DELETE s FROM resume_ai_suggestion s LEFT JOIN ai_run r ON r.request_id=s.request_id
            LEFT JOIN ai_conversation c ON c.id=s.conversation_id
            WHERE c.id IS NULL OR c.is_deleted=1 OR r.id IS NULL OR r.status IN ('FAILED','CANCELLED')
            """);
        db.update("""
            DELETE b FROM resume_ai_conversation b LEFT JOIN ai_conversation c ON c.id=b.conversation_id
            WHERE c.id IS NULL OR c.is_deleted=1
            """);
    }
}
