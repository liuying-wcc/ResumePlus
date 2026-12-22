package com.wcc.server.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.pojo.config.CustomStyleConfig;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.*;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.*;
import com.wcc.server.utils.ModuleDocuments;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ResumeVersions {
    private final JdbcTemplate db;
    private final ResumeRepository resumes;
    private final ResumeContentRepository modules;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    static void require(boolean valid) {
        if (!valid) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "简历内容已变化或修改超出范围，请重新预览");
    }

    private Resume owned(long id, long uid) {
        Resume r = resumes.getById(id);
        if (r == null || r.getIsDeleted()!=0 || r.getUserId()!=uid)
            throw new BaseException(ErrorCode.NOT_FOUND);
        return r;
    }

    private List<ResumeContent> rows(long id) {
        return modules.lambdaQuery().eq(ResumeContent::getResumeId,id).eq(ResumeContent::getIsDeleted,0)
                .orderByAsc(ResumeContent::getSortOrder).orderByAsc(ResumeContent::getId).list();
    }

    private ObjectNode snapshot(Resume r, List<ResumeContent> rows) {
        ObjectNode doc = JSON.valueToTree(ModuleDocuments.pack(rows));
        for (JsonNode row : doc.path("content"))
            ((ObjectNode)row).put("id",row.path("id").asText());
        doc.put("language",r.getLanguage()).put("templateId",Objects.toString(r.getTemplateId(),null));
        doc.set("style", JSON.valueToTree(r.getCustomStyleJson()));
        return doc;
    }

    private String hash(Resume r, ObjectNode doc) {
        try {
            var bytes = JSON.writeValueAsBytes(Arrays.asList(JSON.convertValue(doc,Map.class),
                    r.getTitle(),r.getIndustry(),r.getTargetJob(),Objects.toString(r.getUpdateTime())));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    @Transactional(readOnly=true)
    public String baseline(long id,long uid,String expected) {
        var r=owned(id,uid);
        String current=hash(r,snapshot(r,rows(id)));
        require(expected==null || expected.equals(current));
        return current;
    }

    // Legacy records have no reliable adoption history. Keep them visible and protected.
    private static final String STATUS = """
            CASE WHEN v.request_id=CONCAT('original:',v.resume_id) THEN 'ORIGINAL'
                 WHEN v.is_adopted=1 THEN 'ADOPTED'
                 WHEN v.is_adopted IS NULL THEN 'LEGACY' ELSE 'PENDING' END
            """;
    private static final String VISIBLE = """
            AND (v.is_adopted IS NULL OR v.is_adopted=1 OR v.request_id=CONCAT('original:',v.resume_id)
                 OR (v.conversation_id=? AND EXISTS (
                     SELECT 1 FROM ai_conversation c WHERE c.id=v.conversation_id AND c.resume_id=v.resume_id
                     AND c.user_id=v.user_id AND c.is_deleted=0)))
            """;

    public List<Map<String,Object>> history(long id,long uid,Long conversationId) {
        owned(id,uid);
        return db.queryForList("""
                SELECT CAST(v.id AS CHAR) AS id, v.version_no AS versionNo, v.summary, v.created_at AS createdAt,
                       %s AS status
                FROM resume_version v WHERE v.resume_id=? AND v.user_id=? %s ORDER BY v.version_no DESC
                """.formatted(STATUS,VISIBLE),id,uid,conversationId);
    }

    private record Version(ObjectNode document,String baseHash,int versionNo,String status) {}

    private Version load(long id,long uid,long version,Long conversationId) {
        var found=db.query("""
                SELECT v.document_json,v.base_hash,v.version_no,%s FROM resume_version v
                WHERE v.id=? AND v.resume_id=? AND v.user_id=? %s
                """.formatted(STATUS,VISIBLE),(rs,n)->{
            try {
                return new Version((ObjectNode)JSON.readTree(rs.getString(1)),rs.getString(2),rs.getInt(3),
                        rs.getString(4));
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        },version,id,uid,conversationId);
        if (found.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND);
        return found.get(0);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> detail(long id,long uid,long version,Long conversationId) {
        var resume=owned(id,uid);
        var official=snapshot(resume,rows(id));
        String current=hash(resume,official);
        var v=load(id,uid,version,conversationId);
        return Map.of("official",official,"document",v.document(),"baseHash",v.baseHash(),"currentHash",current,"versionNo",v.versionNo(),
                "original","ORIGINAL".equals(v.status()),"status",v.status());
    }

    private Version forRun(long id,long uid,long version,String requestId) {
        Long conversationId=db.queryForObject("""
                SELECT conversation_id FROM ai_chat_run WHERE user_id=? AND request_id=?
                AND active_user_id IS NOT NULL AND active_until>UTC_TIMESTAMP(6)
                """,Long.class,uid,requestId);
        return load(id,uid,version,conversationId);
    }

    ObjectNode input(long id,long uid,Long version,String expected,String requestId) {
        var r=owned(id,uid);
        var current=snapshot(r,rows(id));
        require(hash(r,current).equals(expected));
        return version==null ? current : forRun(id,uid,version,requestId).document();
    }

    private void overlay(List<ResumeContent> rows,ObjectNode doc) {
        var content=doc.path("content");
        require(content.size()==rows.size());
        var byId=new HashMap<String,ResumeContent>();
        for(var row:rows) byId.put(row.getId().toString(),row);
        for(int i=0;i<content.size();i++) {
            var saved=content.get(i);
            var row=byId.remove(saved.path("id").asText());
            require(row!=null && row.getModuleType().getCode()==saved.path("moduleType").asInt());
            row.setSortOrder(JSON.convertValue(saved.get("sortOrder"),Integer.class));
            row.setModuleData(JSON.convertValue(saved.get("moduleData"),new TypeReference<Map<String,Object>>(){}));
            rows.set(i,row);
        }
    }

    Map<String,Object> merge(ResumeReadService.Query q,ResumePatch patch) {
        var r=owned(q.resumeId(),q.userId());
        var rows=new ArrayList<>(rows(q.resumeId()));
        var official=snapshot(r,rows);
        require(hash(r,official).equals(q.baseHash()));
        if(q.versionId()!=null) {
            var candidate=forRun(q.resumeId(),q.userId(),q.versionId(),q.requestId()).document();
            return patched(candidate,patch,false);
        }
        // Keep the verified input immutable. Publication happens only in the successful run transaction.
        boolean first=Boolean.FALSE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM resume_version WHERE resume_id=?)",Boolean.class,q.resumeId()));
        return patched(official,patch,first);
    }

    private Map<String,Object> patched(ObjectNode official,ResumePatch patch,boolean first) {
        var candidate=official.deepCopy();
        patch.apply(candidate);
        if(candidate.equals(official)) return Map.of("unchanged",true);
        var sections=ResumeReadService.visibleSections(candidate);
        return first ? Map.of("original",official,"document",candidate,"sections",sections)
                     : Map.of("document",candidate,"sections",sections);
    }

    // Negative IDs exist only in the candidate. Resolve them transactionally on adoption.
    private boolean restoreRows(long id,List<ResumeContent> active,ObjectNode current,ObjectNode saved) {
        var existing=new HashMap<String,JsonNode>();
        for(var item:current.path("content")) existing.put(item.path("id").asText(),item);
        var wanted=new LinkedHashSet<Long>();
        for(var item:saved.path("content")) require(wanted.add(item.path("id").asLong()));
        var restored=new ArrayList<ResumeContent>();
        var removed=new ArrayList<ResumeContent>();
        for(var row:active) {
            if(wanted.remove(row.getId())) restored.add(row);
            else {
                require(row.getModuleType()!=ModuleTypeEnum.BASIC);
                removed.add(row);
            }
        }
        var created=new HashSet<Long>();
        var kinds=EnumSet.noneOf(ModuleTypeEnum.class);
        for(var item:saved.path("content")) {
            long key=item.path("id").asLong();
            require(key!=0);
            var kind=Arrays.stream(ModuleTypeEnum.values())
                    .filter(t->t.getCode()==item.path("moduleType").asInt()).findFirst().orElse(null);
            require(kind!=null && (kind==ModuleTypeEnum.CUSTOM || kinds.add(kind)));
            if(!wanted.contains(key)) continue;
            var row=key<0 ? null : modules.getById(key);
            if(key<0) {
                row=ResumeContent.builder().id(key).resumeId(id).moduleType(kind).build();
                created.add(key);
            } else require(row!=null && Objects.equals(row.getResumeId(),id) && row.getIsDeleted()==1);
            restored.add(row);
        }
        overlay(restored,saved);
        for(var row:removed) {
            row.setIsDeleted((byte)1);
            require(modules.updateById(row));
        }
        for(int i=0;i<restored.size();i++) {
            var row=restored.get(i);
            if(!saved.path("content").get(i).equals(existing.get(row.getId().toString()))) {
                row.setIsDeleted((byte)0);
                if(created.contains(row.getId())) {
                    row.setId(null);
                    require(modules.save(row) && row.getId()!=null && row.getId()>0);
                    ((ObjectNode)saved.path("content").get(i)).put("id",row.getId().toString());
                } else require(modules.updateById(row));
            }
        }
        return !created.isEmpty();
    }

    void apply(long id,long uid,long version,String expected,Long conversationId) {
        var r=owned(id,uid);
        var rows=new ArrayList<>(rows(id));
        var current=snapshot(r,rows);
        var selected=load(id,uid,version,conversationId);
        var saved=selected.document();
        boolean same=current.equals(saved);
        require(same || hash(r,current).equals(expected));
        if ("PENDING".equals(selected.status()) || "LEGACY".equals(selected.status())) {
            require(db.update("""
                    UPDATE resume_version SET is_adopted=1, adopted_at=COALESCE(adopted_at,UTC_TIMESTAMP(3))
                    WHERE id=? AND resume_id=? AND user_id=? AND (is_adopted=0 OR is_adopted IS NULL)
                    """,version,id,uid)==1);
        }
        if (same) return;
        if(restoreRows(id,rows,current,saved)) {
            require("PENDING".equals(selected.status()));
            require(db.update("UPDATE resume_version SET document_json=? WHERE id=? AND resume_id=? AND user_id=?",
                    saved.toString(),version,id,uid)==1);
        }
        boolean clearTemplate=!saved.hasNonNull("templateId") && r.getTemplateId()!=null;
        boolean clearStyle=!saved.hasNonNull("style") && r.getCustomStyleJson()!=null;
        if(clearTemplate || clearStyle) {
            require(resumes.lambdaUpdate().eq(Resume::getId,id).eq(Resume::getUserId,uid)
                    .set(clearTemplate,Resume::getTemplateId,null)
                    .set(clearStyle,Resume::getCustomStyleJson,null).update());
        }
        r.setTemplateId(saved.hasNonNull("templateId") ? saved.get("templateId").asLong() : null);
        r.setLanguage(saved.path("language").asText("zh-CN"));
        r.setCustomStyleJson(JSON.convertValue(saved.get("style"),CustomStyleConfig.class));
        r.setUpdateTime(LocalDateTime.now());
        r.setLastCompileTime(r.getUpdateTime());
        r.setUpdateUser(uid);
        require(resumes.updateById(r));
    }

    public void clear(long id,long uid) {
        db.update("DELETE FROM resume_version WHERE resume_id=? AND user_id=?",id,uid);
    }
}
