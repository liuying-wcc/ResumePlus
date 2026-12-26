package com.wcc.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiReference;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.service.ResumeReadService.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class ResumeSuggestions {
    private final JdbcTemplate db;
    private final ResumeReadService reads;
    private final ResumeConversations links;
    private final ResumeContentService content;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Transactional
    public Map<String,Object> submit(Query q, ResumePatch patch) {
        if (patch == null) throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        reads.lockResume(q.resumeId(),q.userId());
        long cid = reads.active(q);
        var original = reads.document(q.resumeId());
        var edited = original.deepCopy();
        patch.apply(edited);
        var changes = ResumeChange.diff(original,edited);
        db.update("DELETE FROM resume_ai_suggestion WHERE request_id=?",q.requestId());
        if (changes.isEmpty()) return Map.of("unchanged",true);
        for (var change : changes) {
            db.update("""
                INSERT INTO resume_ai_suggestion(user_id,resume_id,conversation_id,request_id,
                     operation,content_id,module_type,payload) VALUES(?,?,?,?,?,?,?,?)
                """,q.userId(),q.resumeId(),cid,q.requestId(),change.operation(),change.contentId(),
                    change.moduleType(),change.payload().toString());
        }
        return Map.of("suggestionCount",changes.size(),"sections",ResumeReadService.visibleSections(edited));
    }

    // 查询、引用、采纳和忽略只认最近一次有建议的成功回合。
    private List<ObjectNode> current(Long uid, Long rid, Long cid) {
        links.check(uid,rid,cid);
        return db.query("""
            SELECT s.* FROM resume_ai_suggestion s JOIN (
              SELECT a.request_id,a.user_id,a.resume_id,a.conversation_id
              FROM resume_ai_suggestion a JOIN ai_run r ON r.request_id=a.request_id
              WHERE a.user_id=? AND a.resume_id=? AND a.conversation_id=? AND r.status='SUCCEEDED'
                AND r.conversation_id=a.conversation_id AND r.user_id=a.user_id
              ORDER BY r.id DESC LIMIT 1
            ) latest USING (request_id,user_id,resume_id,conversation_id) ORDER BY s.id
            """,(rs,i) -> {
                try {
                    var card = (ObjectNode)JSON.readTree(rs.getString("payload"));
                    card.put("id",rs.getString("id")).put("operation",rs.getString("operation"));
                    card.put("contentId",rs.getString("content_id"));
                    card.put("moduleType",rs.getObject("module_type",Integer.class));
                    return card;
                } catch (JsonProcessingException e) { throw new IllegalStateException(e); }
            },uid,rid,cid);
    }

    @Transactional
    public List<ObjectNode> list(Long uid, Long rid, Long cid) {
        reads.lockResume(rid,uid);
        return reads.busy(rid,uid) ? List.of() : current(uid,rid,cid);
    }

    private static ObjectNode find(List<ObjectNode> cards, String id) {
        return cards.stream().filter(c -> c.path("id").asText().equals(id)).findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.NOT_FOUND,"建议已失效，请刷新后重试"));
    }

    private static ModuleTypeEnum kind(JsonNode row) {
        int code = row.path("moduleType").asInt();
        return Arrays.stream(ModuleTypeEnum.values()).filter(t -> t.getCode()==code)
                .findFirst().orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT));
    }

    private static String type(JsonNode card) {
        return card.hasNonNull("moduleType") ? kind(card).name() : "ORDER";
    }

    private static JsonNode target(JsonNode document, String id) {
        for (var row : document.path("content")) if (row.path("id").asText().equals(id)) return row;
        throw new BaseException(ErrorCode.NOT_FOUND,"引用模块已删除，请重新选择");
    }

    // 排序只向模型提供名称，原始内容 ID 留在服务内部。
    private static String note(JsonNode card, JsonNode document) {
        if (card.has("order")) {
            var names = new StringJoiner(" → ");
            for (var id : card.path("order")) {
                var row = target(document,id.asText());
                var kind = kind(row);
                names.add(kind == ModuleTypeEnum.CUSTOM
                        ? ResumePrivacy.mask(row.at("/moduleData/title").asText(),false,new ArrayList<>())
                        : kind.getName());
            }
            return "建议顺序：" + names;
        }
        if (card.has("position")) return "新增位置：" + (card.path("position").asInt()+1);
        var hidden = card.at("/moduleData/headerHidden");
        if (hidden.isBoolean()) return hidden.asBoolean() ? "隐藏基本信息" : "显示基本信息";
        return "";
    }

    private static Map<String,Object> quote(ObjectNode card, JsonNode document) {
        var id = card.path("contentId").asText("");
        if (!id.isEmpty()) target(document,id);
        var data = card.has("moduleData") ? ResumeReadService.clean(card.get("moduleData"),"") : Map.of();
        return Map.of("source","SUGGESTION","operation",card.path("operation").asText(),
                "type",type(card),"data",data,"contentId",id,"note",note(card,document));
    }

    @Transactional
    public Map<String,Object> bind(Query q, Long cid, List<AiReference> references) {
        links.bind(q,cid);
        var cards = current(q.userId(),q.resumeId(),cid);
        var selected = new ArrayList<Map<String,Object>>();
        var doc = references == null || references.isEmpty() ? null : reads.document(q.resumeId());
        List<Map<String,Object>> sections = null;
        if (references != null) for (var ref : references) {
            if (ref==null || !ref.valid()) throw new BaseException(ErrorCode.INVALID_ARGUMENT);
            if ("SUGGESTION".equals(ref.source())) {
                selected.add(quote(find(cards,ref.id()),doc));
            } else {
                if (sections==null) sections=ResumeReadService.visibleSections(doc);
                var row=sections.stream().filter(s -> ref.id().equals(s.get("contentId"))).findFirst()
                        .orElseThrow(() -> new BaseException(ErrorCode.NOT_FOUND));
                var item=new HashMap<>(row);
                item.put("source","RESUME");
                selected.add(item);
            }
        }
        var available=cards.stream().map(c -> Map.of("id",c.path("id").asText(),"type",type(c),
                "operation",c.path("operation").asText())).toList();
        return Map.of("references",selected,"available",available);
    }

    @Transactional
    public Map<String,Object> read(Query q, String suggestionId) {
        reads.lockResume(q.resumeId(),q.userId());
        long cid=reads.active(q);
        var doc=reads.document(q.resumeId());
        if (suggestionId!=null)
            return quote(find(current(q.userId(),q.resumeId(),cid),suggestionId),doc);
        return Map.of("sections",ResumeReadService.visibleSections(doc));
    }

    @Transactional
    public void resolve(Long uid, Long rid, Long cid, Long id, boolean apply) {
        reads.writable(rid,uid);
        var card=find(current(uid,rid,cid),id.toString());
        links.prune(cid);
        if (apply) applyCard(uid,rid,card);
        if (db.update("DELETE FROM resume_ai_suggestion WHERE id=? AND user_id=? AND resume_id=? AND conversation_id=?",
                id,uid,rid,cid)!=1)
            throw new BaseException(ErrorCode.CONFLICT);
    }

    private static Map<String,Object> fields(JsonNode data) {
        return JSON.convertValue(data,new TypeReference<>() {});
    }

    void applyCard(Long uid, Long rid, ObjectNode card) {
        var rows=new LinkedHashMap<Long,JsonNode>();
        for (var row:reads.document(rid).path("content")) rows.put(row.path("id").asLong(),row);
        int type=card.path("moduleType").asInt();
        long target=card.path("contentId").asLong();
        var ids=new ArrayList<Long>();
        rows.forEach((id,row) -> { if(row.path("moduleType").asInt()!=1) ids.add(id); });
        if (target!=0 && (!rows.containsKey(target) || rows.get(target).path("moduleType").asInt()!=type))
            throw new BaseException(ErrorCode.CONFLICT,"目标模块已删除");
        switch(card.path("operation").asText()) {
            case "UPDATE" -> {
                var data=fields(card.path("moduleData"));
                if (type==1) {
                    var basic=fields(rows.get(target).path("moduleData"));
                    basic.putAll(data);
                    data=basic;
                }
                content.updateModule(rid,uid,target,data);
            }
            case "ADD" -> {
                var data=fields(card.path("moduleData"));
                long added=content.createModule(rid,uid,type,data).getId();
                if(type!=6) content.updateModule(rid,uid,added,data);
                ids.add(Math.min(ids.size(),card.path("position").asInt()),added);
                content.reorder(rid,uid,ids);
            }
            case "DELETE" -> content.deleteModule(rid,uid,target);
            case "REORDER" -> {
                var order=new ArrayList<Long>();
                for(var item:card.path("order")) order.add(item.asLong());
                if(!ids.containsAll(order)) throw new BaseException(ErrorCode.CONFLICT,"模块列表已变化");
                var positions=new HashSet<>(order);
                var next=order.iterator();
                ids.replaceAll(item -> positions.contains(item) ? next.next() : item);
                content.reorder(rid,uid,ids);
            }
            default -> throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        }
    }
}
