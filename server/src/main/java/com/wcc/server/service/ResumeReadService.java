package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.server.utils.ModuleDocuments;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ResumeReadService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final JdbcTemplate db;
    private final com.wcc.server.repository.ResumeContentRepository modules;
    private static final String ACTIVE = """
        SELECT r.request_id FROM ai_run r JOIN ai_conversation c ON c.id=r.conversation_id
        JOIN resume_ai_conversation b ON b.conversation_id=c.id AND b.user_id=c.user_id
        WHERE b.resume_id=? AND c.user_id=? AND r.user_id=c.user_id AND c.is_deleted=0
        AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6)
        """;

    /** CLI only reads saved content. Never run editor initialization or expose contact fields. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<Map<String,Object>> cliSections(long id, long uid) {
        if (db.queryForList("SELECT id FROM resume WHERE id=? AND user_id=? AND is_deleted=0",id,uid).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
        return visibleSections(document(id));
    }

    public boolean busy(Long id, Long uid) {
        return !db.queryForList(ACTIVE, String.class, id, uid).isEmpty();
    }

    // 与创建执行时的行锁串行化，只覆盖短事务。
    void lockResume(Long id, Long uid) {
        if (db.queryForList("SELECT id FROM resume WHERE id=? AND user_id=? AND is_deleted=0 FOR UPDATE",id,uid).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
    }

    public void writable(Long id, Long uid) {
        lockResume(id,uid);
        if (!db.queryForList(ACTIVE+" FOR SHARE",String.class,id,uid).isEmpty())
            throw new BaseException(ErrorCode.INVALID_ARGUMENT,"AI 正在回答，暂时无法修改这份简历");
    }

    public record Query(Long userId, Long resumeId, String requestId) {}

    long active(Query q) {
        var ids = db.queryForList("""
            SELECT r.conversation_id FROM ai_run r
            JOIN ai_conversation c ON c.id=r.conversation_id AND c.user_id=r.user_id
            JOIN resume_ai_conversation b ON b.conversation_id=c.id AND b.user_id=c.user_id
            WHERE r.request_id=? AND r.user_id=? AND b.resume_id=? AND c.is_deleted=0
            AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6) FOR SHARE
            """,Long.class,q.requestId(),q.userId(),q.resumeId());
        if (ids.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND);
        return ids.get(0);
    }

    ObjectNode document(Long id) {
        var rows = modules.lambdaQuery().eq(ResumeContent::getResumeId,id)
                .eq(ResumeContent::getIsDeleted,0).list();
        ObjectNode doc = JSON.valueToTree(ModuleDocuments.pack(rows));
        for (var row : doc.path("content")) ((ObjectNode)row).put("id", row.path("id").asText());
        return doc;
    }

    static List<Map<String,Object>> visibleSections(com.fasterxml.jackson.databind.JsonNode document) {
        var sections=new ArrayList<Map<String,Object>>();
        for(var row:document.path("content")) {
            var data=row.path("moduleData");
            var type=Arrays.stream(com.wcc.pojo.enums.ModuleTypeEnum.values())
                .filter(t->t.getCode()==row.path("moduleType").asInt()).findFirst().orElseThrow();
            if(type.getCode()==1 && data.path("headerHidden").asBoolean()) continue;
            sections.add(Map.of("contentId",row.path("id").asText(),"type",type.name(),"data",clean(data,"")));
        }
        return sections;
    }

    private static final Set<String> VISIBLE=Set.of("intent","items","position","city","salary","status","school",
        "major","degree","studyType","startDate","endDate","company","name","role","description","highlights",
        "title","content","category","skills","current","level","text");

    static Object clean(com.fasterxml.jackson.databind.JsonNode node,String key) {
        if(node.isBoolean()) return node.booleanValue();
        if(node.isArray()) {
            var values=new ArrayList<Object>();
            for(var item:node) values.add(clean(item,key));
            return values;
        }
        if(node.isObject()) {
            var result=new LinkedHashMap<String,Object>();
            node.fields().forEachRemaining(e->{
                if(e.getValue().isNull()) return;
                String field=e.getKey();
                if(key.isEmpty() ? Set.of("intent","items","content","title","skills","description").contains(field)
                        : VISIBLE.contains(field)) result.put(field,clean(e.getValue(),field));
            });
            return result;
        }
        return ResumePrivacy.mask(node.asText(""),"content".equals(key)||"description".equals(key),new ArrayList<>());
    }
}
