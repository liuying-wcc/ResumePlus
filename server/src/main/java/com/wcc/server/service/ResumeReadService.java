package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ResumeReadService {
    private final JdbcTemplate db;
    private final ResumeVersions versions;
    private static final String ACTIVE = """
        SELECT r.request_id FROM ai_chat_run r JOIN ai_conversation c ON c.id=r.conversation_id
        WHERE c.resume_id=? AND c.user_id=? AND r.user_id=c.user_id AND c.is_deleted=0
        AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6)
        """;

    public boolean busy(Long id, Long uid) {
        return !db.queryForList(ACTIVE, String.class, id, uid).isEmpty();
    }

    // 与创建执行时的行锁串行化，只覆盖短事务。
    public void writable(Long id, Long uid) {
        if (db.queryForList("SELECT id FROM resume WHERE id=? AND user_id=? AND is_deleted=0 FOR UPDATE",id,uid).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
        if (!db.queryForList(ACTIVE+" FOR SHARE",String.class,id,uid).isEmpty())
            throw new BaseException(ErrorCode.INVALID_ARGUMENT,"AI 正在回答，暂时无法修改这份简历");
    }

    @Transactional
    public void apply(long id,long uid,long version,String expected,Long conversationId) {
        writable(id,uid);
        versions.apply(id,uid,version,expected,conversationId);
    }

    public record Query(Long userId,Long resumeId,String requestId,Long versionId,String baseHash) {}

    private void active(Query q) {
        if(!db.queryForList(ACTIVE,String.class,q.resumeId(),q.userId()).contains(q.requestId()))
            throw new BaseException(ErrorCode.NOT_FOUND);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> read(Query q) {
        active(q);
        var document=versions.input(q.resumeId(),q.userId(),q.versionId(),q.baseHash(),q.requestId());
        return Map.of("sections",visibleSections(document));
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

    @Transactional(readOnly=true)
    public Map<String,Object> submit(Query q,ResumePatch patch) {
        active(q);
        ResumeVersions.require(patch!=null);
        return versions.merge(q,patch);
    }

    private static final Set<String> VISIBLE=Set.of("intent","items","position","city","salary","status","school",
        "major","degree","studyType","startDate","endDate","company","name","role","description","highlights",
        "title","content","category","skills","current","level","text");

    private static Object clean(com.fasterxml.jackson.databind.JsonNode node,String key) {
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
