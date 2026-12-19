package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.ResumeContent;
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

    public record Query(Long userId, Long resumeId, String requestId, String sectionType, Long contentId, Integer itemIndex, String sectionTitle, Long versionId, String baseHash) {}

    @Transactional(readOnly=true)
    public Map<String,Object> read(Query q, boolean single) {
        if (!db.queryForList(ACTIVE,String.class,q.resumeId(),q.userId()).contains(q.requestId())
                || db.queryForList("SELECT id FROM resume WHERE id=? AND user_id=? AND is_deleted=0",q.resumeId(),q.userId()).isEmpty())
            throw new BaseException(ErrorCode.NOT_FOUND);
        String title = q.sectionTitle()==null ? null : q.sectionTitle().strip();
        if (title!=null && (!single || title.isEmpty() || title.codePointCount(0,title.length())>30
                || q.sectionType()!=null && !"CUSTOM".equals(q.sectionType())))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT,"请指定有效的自定义模块标题");
        if (single && q.contentId()==null && q.sectionType()==null && title==null)
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        var sections=new ArrayList<Map<String,Object>>();
        for (var c:versions.input(q.resumeId(),q.userId(),q.versionId(),q.baseHash(),q.requestId())) {
            String type=c.getModuleType().name();
            if (single && ((q.contentId()!=null && !q.contentId().equals(c.getId()))
                    || (q.sectionType()!=null && !type.equals(q.sectionType())))) continue;
            var data=new LinkedHashMap<String,Object>();
            if(c.getModuleData()!=null) c.getModuleData().forEach((key,value)->{
                if (Set.of("intent","items","content","title","summary","skills","description").contains(key))
                    data.put(key,cleanField(key,value));
            });
            if (title!=null && (!"CUSTOM".equals(type)
                    || !title.equals(Objects.toString(data.get("title"),"").strip()))) continue;
            boolean singleton = Set.of("BASIC","HONORS","CUSTOM").contains(type)
                    || ("SKILL".equals(type) && (!(data.get("items") instanceof List<?> skills) || skills.isEmpty()));
            if (single && singleton && q.itemIndex()!=null && q.itemIndex()!=1)
                throw new BaseException(ErrorCode.INVALID_ARGUMENT,"该模块没有指定条目");
            if(single && !singleton && q.itemIndex()!=null) {
                int index=q.itemIndex()-1;
                if (!(data.get("items") instanceof List<?> list) || index<0 || index>=list.size())
                    throw new BaseException(ErrorCode.NOT_FOUND);
                data.put("items",List.of(list.get(index)));
                data.put("itemIndex",q.itemIndex());
            }
            sections.add(Map.of("contentId",c.getId().toString(),"type",type,"data",data));
        }
        if(sections.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND);
        // 同名或未指定标题时，只披露候选目录，待明确后再取正文。
        if (single && sections.size()>1 && (title!=null || "CUSTOM".equals(q.sectionType()))) {
            var choices=sections.stream().map(s -> Map.of("contentId",s.get("contentId"),
                    "title",Objects.toString(((Map<?,?>)s.get("data")).get("title"),"").strip())).toList();
            return Map.of("sections",List.of(),"choices",choices,"needsSelection",true);
        }
        return Map.of("sections",sections);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> submit(Query q,ResumePatch patch) {
        var messages=db.queryForList("""
                SELECT m.content FROM ai_chat_run r JOIN ai_conversation c ON c.id=r.conversation_id
                JOIN ai_message m ON m.id=r.user_message_id
                WHERE c.resume_id=? AND c.user_id=? AND c.is_deleted=0 AND r.user_id=c.user_id
                AND r.request_id=? AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6)
                """,String.class,q.resumeId(),q.userId(),q.requestId());
        ResumeVersions.require(messages.size()==1 && patch!=null);
        return versions.merge(q,patch,messages.get(0));
    }

    private static Object cleanField(String key,Object value) {
        if (value instanceof String html && ("description".equals(key) || "content".equals(key)))
            return new ResumeRichText(html).material();
        return clean(value);
    }

    static Object clean(Object value) {
        if(value instanceof List<?> list) return list.stream().map(ResumeReadService::clean).toList();
        if(value instanceof Map<?,?> map) {
            var out=new LinkedHashMap<String,Object>();
            map.forEach((key,v)->{
                if(Set.of("position","city","school","major","degree","studyType","startDate","endDate",
                        "company","name","role","description","highlights","title","content","skills","current","level","text")
                        .contains(key.toString())) out.put(key.toString(),cleanField(key.toString(),v));
            });
            return out;
        }
        return Objects.toString(value,"").replaceAll("<[^>]*>"," ")
                .replaceAll("(?i)(https?://\\S+|data:image/\\S+|[\\w.+-]+@[\\w.-]+|(?<!\\d)\\d[\\d -]{9,17}[\\dxX](?!\\d))","[已隐藏]").trim();
    }
}
