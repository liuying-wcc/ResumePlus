package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.utils.ModuleDocuments;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式简历行锁、AI 写入保护与路线 B 10 模块脱敏读取服务。
 */
@Service
@RequiredArgsConstructor
public class ResumeReadService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> INTENT_KEYS = List.of("position", "city", "salary", "status");
    private static final List<String> EDU_TEXT_KEYS = List.of(
            "school", "major", "degree", "studyType", "startDate", "endDate", "gpa", "rank", "courses");
    private static final List<String> EXP_TEXT_KEYS = List.of(
            "company", "role", "department", "startDate", "endDate");
    private static final List<String> PROJECT_TEXT_KEYS = List.of(
            "name", "role", "startDate", "endDate", "description");

    private static final String ACTIVE = """
            SELECT r.request_id FROM ai_run r JOIN ai_conversation c ON c.id=r.conversation_id
            JOIN resume_ai_conversation b ON b.conversation_id=c.id AND b.user_id=c.user_id
            WHERE b.resume_id=? AND c.user_id=? AND r.user_id=c.user_id AND c.is_deleted=0
            AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6)
            """;

    private final JdbcTemplate db;
    private final ResumeContentRepository modules;

    public boolean busy(Long id, Long uid) {
        return !db.queryForList(ACTIVE, String.class, id, uid).isEmpty();
    }

    // 与创建执行时的行锁串行化，只覆盖短事务。
    void lockResume(Long id, Long uid) {
        if (db.queryForList(
                "SELECT id FROM resume WHERE id=? AND user_id=? AND is_deleted=0 FOR UPDATE", id, uid).isEmpty()) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }
    }

    public void writable(Long id, Long uid) {
        lockResume(id, uid);
        if (!db.queryForList(ACTIVE + " FOR SHARE", String.class, id, uid).isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "AI 正在回答，暂时无法修改这份简历");
        }
    }

    public record Query(Long userId, Long resumeId, String requestId) {}

    long active(Query q) {
        if (q == null || q.userId() == null || q.resumeId() == null || q.requestId() == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        }
        var ids = db.queryForList("""
                SELECT r.conversation_id FROM ai_run r
                JOIN ai_conversation c ON c.id=r.conversation_id AND c.user_id=r.user_id
                JOIN resume_ai_conversation b ON b.conversation_id=c.id AND b.user_id=c.user_id
                WHERE r.request_id=? AND r.user_id=? AND b.resume_id=? AND c.is_deleted=0
                AND r.active_user_id IS NOT NULL AND r.active_until>UTC_TIMESTAMP(6) FOR SHARE
                """, Long.class, q.requestId(), q.userId(), q.resumeId());
        if (ids.isEmpty()) {
            throw new BaseException(ErrorCode.NOT_FOUND);
        }
        return ids.get(0);
    }

    /** 读取简历未关联岗位时用于兜底检索的求职意向（仅返回脱敏后的非空字段）。 */
    public Map<String, String> readBasicIntent(Long resumeId) {
        ResumeContent basic = modules.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId)
                .eq(ResumeContent::getModuleType, ModuleTypeEnum.BASIC)
                .eq(ResumeContent::getIsDeleted, 0)
                .last("LIMIT 1")
                .one();
        if (basic == null || basic.getModuleData() == null) {
            return Map.of();
        }
        Object rawIntent = basic.getModuleData().get("intent");
        if (!(rawIntent instanceof Map<?, ?> intentMap)) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (String key : INTENT_KEYS) {
            Object val = intentMap.get(key);
            if (val instanceof String str && !str.isBlank()) {
                result.put(key, ResumePrivacy.mask(str.strip(), false, new ArrayList<>()));
            }
        }
        return result;
    }

    ObjectNode document(Long id) {
        var rows = modules.lambdaQuery()
                .eq(ResumeContent::getResumeId, id)
                .eq(ResumeContent::getIsDeleted, 0)
                .list();
        ObjectNode doc = JSON.valueToTree(ModuleDocuments.pack(rows));
        for (var row : doc.path("content")) {
            ((ObjectNode) row).put("id", row.path("id").asText());
        }
        return doc;
    }

    static ModuleTypeEnum resolveModuleType(int code) {
        return Arrays.stream(ModuleTypeEnum.values())
                .filter(t -> t.getCode() == code)
                .findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的模块类型"));
    }

    static List<Map<String, Object>> visibleSections(JsonNode document) {
        var sections = new ArrayList<Map<String, Object>>();
        for (var row : document.path("content")) {
            var data = row.path("moduleData");
            var type = resolveModuleType(row.path("moduleType").asInt());
            if (type == ModuleTypeEnum.BASIC && data.path("headerHidden").asBoolean()) {
                continue;
            }
            sections.add(Map.of(
                    "contentId", row.path("id").asText(),
                    "type", type.name(),
                    "data", cleanModuleData(type, data)));
        }
        return sections;
    }

    /** 按路线 B 模块类型精确清洗与脱敏模块内容，绝不泄露个人联系方式/照片/样式配置。 */
    static Map<String, Object> cleanModuleData(ModuleTypeEnum kind, JsonNode data) {
        if (kind == null || data == null || !data.isObject()) {
            return Map.of();
        }
        return switch (kind) {
            case BASIC -> cleanBasic(data);
            case CUSTOM -> cleanCustom(data);
            case SUMMARY, HONORS, SKILL, EDU, WORK, INTERN, PROJECT, OPENSOURCE -> {
                var items = new ArrayList<Map<String, Object>>();
                JsonNode rawItems = data.path("items");
                if (rawItems.isArray()) {
                    for (JsonNode item : rawItems) {
                        if (item.isObject()) {
                            items.add(cleanProfileItem(kind, item));
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("items", items);
                yield out;
            }
        };
    }

    /** 按路线 B 模块结构脱敏单条经历/技能/总结/项目/开源素材（正式简历条目与 profile_item 共用）。 */
    static Map<String, Object> cleanProfileItem(ModuleTypeEnum kind, JsonNode item) {
        if (kind == null || item == null || !item.isObject()) {
            return Map.of();
        }
        return switch (kind) {
            case SUMMARY, HONORS -> cleanRichItem(item, false);
            case SKILL -> cleanRichItem(item, true);
            case EDU -> cleanEducationItem(item);
            case WORK, INTERN -> cleanExperienceItem(item);
            case PROJECT -> cleanProjectItem(item);
            case OPENSOURCE -> cleanOpensourceItem(item);
            case BASIC -> cleanBasic(item);
            case CUSTOM -> cleanCustom(item);
        };
    }

    private static Map<String, Object> cleanBasic(JsonNode data) {
        Map<String, Object> out = new LinkedHashMap<>();
        JsonNode intentNode = data.path("intent");
        if (intentNode.isObject()) {
            Map<String, Object> intent = new LinkedHashMap<>();
            for (String key : INTENT_KEYS) {
                JsonNode v = intentNode.get(key);
                if (v != null && v.isTextual()) {
                    intent.put(key, maskPlain(v.asText("")));
                }
            }
            out.put("intent", intent);
        }
        return out;
    }

    private static Map<String, Object> cleanCustom(JsonNode data) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (data.hasNonNull("title")) {
            out.put("title", maskPlain(data.path("title").asText("")));
        }
        if (data.hasNonNull("content")) {
            out.put("content", maskRich(data.path("content").asText("")));
        }
        return out;
    }

    private static Map<String, Object> cleanRichItem(JsonNode item, boolean includeName) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (item.hasNonNull("id") && item.path("id").isTextual()) {
            out.put("id", item.path("id").asText(""));
        }
        if (includeName && item.hasNonNull("name") && item.path("name").isTextual()) {
            out.put("name", maskPlain(item.path("name").asText("")));
        }
        out.put("content", maskRich(item.path("content").asText("")));
        return out;
    }

    private static Map<String, Object> cleanEducationItem(JsonNode item) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : EDU_TEXT_KEYS) {
            if (item.hasNonNull(key)) {
                out.put(key, maskPlain(item.path(key).asText("")));
            }
        }
        if (item.hasNonNull("expectedGraduation") && item.path("expectedGraduation").isBoolean()) {
            out.put("expectedGraduation", item.path("expectedGraduation").asBoolean());
        }
        return out;
    }

    private static Map<String, Object> cleanExperienceItem(JsonNode item) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : EXP_TEXT_KEYS) {
            if (item.hasNonNull(key)) {
                out.put(key, maskPlain(item.path(key).asText("")));
            }
        }
        if (item.hasNonNull("isCurrent") && item.path("isCurrent").isBoolean()) {
            out.put("isCurrent", item.path("isCurrent").asBoolean());
        }
        if (item.path("techStack").isArray()) {
            out.put("techStack", cleanStringArray(item.path("techStack")));
        }
        if (item.path("bullets").isArray()) {
            out.put("bullets", cleanBulletArray(item.path("bullets")));
        }
        return out;
    }

    private static Map<String, Object> cleanProjectItem(JsonNode item) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : PROJECT_TEXT_KEYS) {
            if (item.hasNonNull(key)) {
                out.put(key, maskPlain(item.path(key).asText("")));
            }
        }
        if (item.hasNonNull("isCurrent") && item.path("isCurrent").isBoolean()) {
            out.put("isCurrent", item.path("isCurrent").asBoolean());
        }
        if (item.hasNonNull("link")) {
            out.put("link", ResumePrivacy.readPublicUrl(item.path("link").asText("")));
        }
        if (item.path("techStack").isArray()) {
            out.put("techStack", cleanStringArray(item.path("techStack")));
        }
        if (item.path("highlights").isArray()) {
            out.put("highlights", cleanBulletArray(item.path("highlights")));
        }
        return out;
    }

    private static Map<String, Object> cleanOpensourceItem(JsonNode item) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (item.hasNonNull("projectName")) {
            out.put("projectName", maskPlain(item.path("projectName").asText("")));
        }
        if (item.hasNonNull("date")) {
            out.put("date", maskPlain(item.path("date").asText("")));
        }
        if (item.hasNonNull("projectUrl")) {
            out.put("projectUrl", ResumePrivacy.readPublicUrl(item.path("projectUrl").asText("")));
        }
        if (item.hasNonNull("contributionUrl")) {
            out.put("contributionUrl", ResumePrivacy.readPublicUrl(item.path("contributionUrl").asText("")));
        }
        if (item.hasNonNull("description")) {
            out.put("description", maskRich(item.path("description").asText("")));
        }
        return out;
    }

    private static List<String> cleanStringArray(JsonNode arrayNode) {
        List<String> list = new ArrayList<>();
        for (JsonNode elem : arrayNode) {
            if (elem.isTextual()) {
                list.add(maskPlain(elem.asText("")));
            }
        }
        return list;
    }

    private static List<Map<String, Object>> cleanBulletArray(JsonNode arrayNode) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (JsonNode elem : arrayNode) {
            if (elem.isObject()) {
                Map<String, Object> bullet = new LinkedHashMap<>();
                if (elem.hasNonNull("id") && elem.path("id").isTextual()) {
                    bullet.put("id", elem.path("id").asText(""));
                }
                bullet.put("content", maskRich(elem.path("content").asText("")));
                list.add(bullet);
            } else if (elem.isTextual()) {
                list.add(Map.of("content", maskRich(elem.asText(""))));
            }
        }
        return list;
    }

    private static String maskPlain(String text) {
        return ResumePrivacy.mask(text, false, new ArrayList<>());
    }

    private static String maskRich(String html) {
        return ResumePrivacy.mask(html, true, new ArrayList<>());
    }
}
