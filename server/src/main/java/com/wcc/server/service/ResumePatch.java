package com.wcc.server.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.utils.ModuleDocuments;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 路线 B 10 模块 AI 补丁校验与内存合并器（9 大标准内置模块 + CUSTOM）：
 * - 禁止删除或重复创建任何内置标准模块，仅允许增删自定义模块 CUSTOM；
 * - 3 个结构化公开链接（PROJECT.link / OPENSOURCE.projectUrl / OPENSOURCE.contributionUrl）校验 http/https 后放行；
 * - 合并后强执行 ModuleDocuments.validate，不合格补丁直接抛 422 Correction 拒绝落库。
 */
public record ResumePatch(List<Section> sections, List<String> deleted) {

    public record Section(String id, String type, ObjectNode fields, List<Entry> entries) {}

    public record Entry(Integer source, ObjectNode fields) {}

    public static final class Correction extends BaseException {
        public final String reason;

        Correction(String reason) {
            super(ErrorCode.INVALID_ARGUMENT, reason);
            this.reason = reason;
        }
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private static final Map<ModuleTypeEnum, Set<String>> ALLOWED_FIELDS = Map.of(
            ModuleTypeEnum.BASIC, Set.of("position", "city", "salary", "status"),
            ModuleTypeEnum.SUMMARY, Set.of("content"),
            ModuleTypeEnum.HONORS, Set.of("content"),
            ModuleTypeEnum.SKILL, Set.of("name", "content"),
            ModuleTypeEnum.EDU, Set.of(
                    "school", "major", "degree", "studyType", "startDate", "endDate",
                    "expectedGraduation", "gpa", "rank", "courses"),
            ModuleTypeEnum.WORK, Set.of(
                    "company", "role", "department", "startDate", "endDate", "isCurrent", "techStack", "bullets"),
            ModuleTypeEnum.INTERN, Set.of(
                    "company", "role", "department", "startDate", "endDate", "isCurrent", "techStack", "bullets"),
            ModuleTypeEnum.PROJECT, Set.of(
                    "name", "role", "startDate", "endDate", "isCurrent", "link", "techStack", "description", "highlights"),
            ModuleTypeEnum.OPENSOURCE, Set.of(
                    "projectName", "date", "projectUrl", "contributionUrl", "description"),
            ModuleTypeEnum.CUSTOM, Set.of("title", "content")
    );

    private static final Set<ModuleTypeEnum> LIST_MODULES = EnumSet.of(
            ModuleTypeEnum.SUMMARY,
            ModuleTypeEnum.EDU,
            ModuleTypeEnum.WORK,
            ModuleTypeEnum.INTERN,
            ModuleTypeEnum.PROJECT,
            ModuleTypeEnum.OPENSOURCE,
            ModuleTypeEnum.SKILL,
            ModuleTypeEnum.HONORS
    );

    private static final Set<ModuleTypeEnum> RICH_ID_LIST_MODULES = EnumSet.of(
            ModuleTypeEnum.SUMMARY,
            ModuleTypeEnum.SKILL,
            ModuleTypeEnum.HONORS
    );

    private static final Set<String> BOOLEAN_FIELDS = Set.of("expectedGraduation", "isCurrent");
    private static final Set<String> BULLET_FIELDS = Set.of("bullets", "highlights");

    static void check(boolean ok) {
        if (!ok) {
            throw new Correction("INVALID_ENTRY");
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) {
            throw new Correction(reason);
        }
    }

    public void apply(ObjectNode doc) {
        check(sections != null && deleted != null);
        JsonNode original = doc.path("content");
        Map<String, ObjectNode> byId = new HashMap<>();
        ObjectNode basic = null;
        for (JsonNode node : original) {
            ObjectNode row = (ObjectNode) node;
            if (row.path("moduleType").asInt() == ModuleTypeEnum.BASIC.getCode()) {
                basic = row;
                if (row.path("moduleData").path("headerHidden").asBoolean()) {
                    continue;
                }
            }
            check(byId.put(row.path("id").asText(), row) == null);
        }

        // 路线 B 严禁删除任何内置标准模块，仅允许删除 CUSTOM。
        for (String id : deleted) {
            ObjectNode row = byId.remove(id);
            check(row != null, "INVALID_SECTION");
            ModuleTypeEnum deletedKind = ResumeReadService.resolveModuleType(row.path("moduleType").asInt());
            check(deletedKind == ModuleTypeEnum.CUSTOM, "BUILTIN_SECTION_IMMUTABLE");
        }

        Set<ModuleTypeEnum> seenBuiltins = EnumSet.noneOf(ModuleTypeEnum.class);
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        for (Section section : sections) {
            check(section != null && section.type() != null, "INVALID_SECTION");
            ModuleTypeEnum kind;
            try {
                kind = ModuleTypeEnum.valueOf(section.type());
            } catch (IllegalArgumentException ex) {
                throw new Correction("INVALID_SECTION");
            }
            if (kind != ModuleTypeEnum.CUSTOM && !seenBuiltins.add(kind)) {
                throw new Correction("INVALID_SECTION");
            }

            ObjectNode row;
            if (section.id() != null && !section.id().isBlank()) {
                row = byId.remove(section.id());
                check(row != null && row.path("moduleType").asInt() == kind.getCode(), "INVALID_SECTION");
            } else if (kind == ModuleTypeEnum.BASIC && basic != null
                    && basic.path("moduleData").path("headerHidden").asBoolean()) {
                row = basic;
            } else {
                check(kind == ModuleTypeEnum.CUSTOM, "BUILTIN_SECTION_IMMUTABLE");
                String tempId = Long.toString(-IdWorker.getId());
                row = JsonNodeFactory.instance.objectNode()
                        .put("id", tempId)
                        .put("moduleType", kind.getCode());
                row.putObject("moduleData");
            }

            ObjectNode moduleData = (ObjectNode) row.get("moduleData");
            updateSection(kind, moduleData, section);
            validateModuleData(kind, moduleData);

            if (kind == ModuleTypeEnum.BASIC) {
                result.insert(0, row);
            } else {
                result.add(row);
            }
        }

        // 所有未被删除的原有模块都必须出现在 sections 中（不允许隐式丢弃或隐藏内置模块）。
        check(byId.isEmpty(), "MISSING_SECTION");

        if (basic != null && !seenBuiltins.contains(ModuleTypeEnum.BASIC)
                && basic.path("moduleData").path("headerHidden").asBoolean()) {
            result.insert(0, basic);
        }

        if (!result.equals(original)) {
            int order = 0;
            for (JsonNode node : result) {
                ObjectNode row = (ObjectNode) node;
                boolean isBasic = row.path("moduleType").asInt() == ModuleTypeEnum.BASIC.getCode();
                row.put("sortOrder", isBasic ? 0 : (order += 10));
            }
            doc.set("content", result);
        }
    }

    private static void updateSection(ModuleTypeEnum kind, ObjectNode data, Section section) {
        if (LIST_MODULES.contains(kind)) {
            check(section.entries() != null
                    && (section.fields() == null || section.fields().isEmpty()));
            JsonNode oldItems = data.path("items");
            ArrayNode nextItems = JsonNodeFactory.instance.arrayNode();
            Set<Integer> used = new HashSet<>();

            for (Entry entry : section.entries()) {
                check(entry != null && entry.fields() != null);
                ObjectNode item;
                if (entry.source() != null) {
                    int idx = entry.source() - 1;
                    check(idx >= 0 && used.add(idx) && oldItems.path(idx).isObject());
                    item = ((ObjectNode) oldItems.get(idx)).deepCopy();
                } else {
                    check(!entry.fields().isEmpty());
                    item = JsonNodeFactory.instance.objectNode();
                }
                writeFields(kind, item, entry.fields());
                if (RICH_ID_LIST_MODULES.contains(kind)) {
                    ensureItemId(item);
                    check(item.path("content").isTextual());
                }
                nextItems.add(item);
            }
            data.set("items", nextItems);
            return;
        }

        check(section.entries() == null && section.fields() != null);
        if (kind == ModuleTypeEnum.BASIC) {
            if (data.path("headerHidden").asBoolean()) {
                data.put("headerHidden", false);
            }
            if (section.fields().isEmpty()) {
                return;
            }
            if (!data.hasNonNull("intent")) {
                data.putObject("intent");
            }
            check(data.get("intent").isObject());
            writeFields(kind, (ObjectNode) data.get("intent"), section.fields());
            return;
        }

        // CUSTOM
        writeFields(kind, data, section.fields());
        String title = data.path("title").asText("").trim();
        if (title.isEmpty() || title.length() > 50) {
            throw new Correction("INVALID_SECTION");
        }
        data.put("title", title);
        if (!data.has("content")) {
            data.put("content", "");
        }
    }

    private static void writeFields(ModuleTypeEnum kind, ObjectNode target, ObjectNode fields) {
        Set<String> allowed = ALLOWED_FIELDS.get(kind);
        check(allowed != null);
        fields.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            check(allowed.contains(key));
            check(value != null && !value.isNull());

            if (BOOLEAN_FIELDS.contains(key)) {
                check(value.isBoolean());
                target.put(key, value.asBoolean());
            } else if ("techStack".equals(key)) {
                writeTechStack(target, value);
            } else if (BULLET_FIELDS.contains(key)) {
                writeBullets(target, key, value);
            } else if (ResumePrivacy.isPublicUrlField(kind, key)) {
                check(value.isTextual());
                target.put(key, ResumePrivacy.writePublicUrl(value.asText("")));
            } else {
                check(value.isTextual());
                boolean rich = isRichTextField(kind, key);
                String oldVal = target.path(key).asText("");
                target.put(key, ResumePrivacy.restore(oldVal, value.asText(""), rich));
            }
        });
    }

    private static void writeTechStack(ObjectNode target, JsonNode value) {
        check(value.isArray());
        // 原有 techStack 若含敏感占位则不允许被直接静默抹除
        JsonNode oldArr = target.path("techStack");
        if (oldArr.isArray()) {
            for (JsonNode oldItem : oldArr) {
                if (oldItem.isTextual()) {
                    ResumePrivacy.restore(oldItem.asText(""), "", false);
                }
            }
        }
        Set<String> dedup = new LinkedHashSet<>();
        for (JsonNode elem : value) {
            check(elem.isTextual());
            String tag = elem.asText("").trim();
            if (tag.isEmpty()) {
                continue;
            }
            check(tag.length() <= 40 && !ResumePrivacy.containsMaskToken(tag));
            dedup.add(tag);
            check(dedup.size() <= 30);
        }
        ArrayNode next = JsonNodeFactory.instance.arrayNode();
        dedup.forEach(next::add);
        target.set("techStack", next);
    }

    private static void writeBullets(ObjectNode target, String key, JsonNode value) {
        check(value.isArray());
        JsonNode oldArr = target.path(key);
        Map<String, String> oldContentById = new HashMap<>();
        if (oldArr.isArray()) {
            for (JsonNode oldElem : oldArr) {
                if (oldElem.isObject()) {
                    String id = oldElem.path("id").asText("");
                    if (!id.isBlank()) {
                        oldContentById.put(id, oldElem.path("content").asText(""));
                    }
                }
            }
        }

        ArrayNode next = JsonNodeFactory.instance.arrayNode();
        Set<String> matchedOldIds = new HashSet<>();
        int count = value.size();
        check(count <= 40);

        for (int i = 0; i < count; i++) {
            JsonNode elem = value.get(i);
            String incomingId = "";
            String incomingContent;
            if (elem.isObject()) {
                JsonNode contentNode = elem.get("content");
                check(contentNode != null && contentNode.isTextual());
                incomingContent = contentNode.asText("");
                if (elem.hasNonNull("id")) {
                    check(elem.get("id").isTextual());
                    incomingId = elem.get("id").asText("").trim();
                }
            } else if (elem.isTextual()) {
                incomingContent = elem.asText("");
            } else {
                throw new Correction("INVALID_ENTRY");
            }

            String oldContent = "";
            String resolvedId = "";
            if (!incomingId.isEmpty() && oldContentById.containsKey(incomingId) && matchedOldIds.add(incomingId)) {
                oldContent = oldContentById.get(incomingId);
                resolvedId = incomingId;
            } else if (oldArr.isArray() && i < oldArr.size()) {
                JsonNode oldElem = oldArr.get(i);
                String oldId = oldElem.isObject() ? oldElem.path("id").asText("") : "";
                if (oldId.isEmpty() || matchedOldIds.add(oldId)) {
                    oldContent = oldElem.isObject() ? oldElem.path("content").asText("") : oldElem.asText("");
                    resolvedId = !oldId.isEmpty() ? oldId : generateItemId();
                } else {
                    resolvedId = generateItemId();
                }
            } else {
                resolvedId = !incomingId.isEmpty() && incomingId.length() <= 64 ? incomingId : generateItemId();
            }

            String restored = ResumePrivacy.restore(oldContent, incomingContent, true);
            ObjectNode bullet = JsonNodeFactory.instance.objectNode();
            bullet.put("id", resolvedId);
            bullet.put("content", restored);
            next.add(bullet);
        }

        // 未被继承的旧条目标记为删除，仍需确认不含受保护密文。
        if (oldArr.isArray()) {
            for (int i = 0; i < oldArr.size(); i++) {
                JsonNode oldElem = oldArr.get(i);
                String oldId = oldElem.isObject() ? oldElem.path("id").asText("") : "";
                boolean wasMatched = (!oldId.isEmpty() && matchedOldIds.contains(oldId))
                        || (oldId.isEmpty() && i < count);
                if (!wasMatched) {
                    String oldContent = oldElem.isObject() ? oldElem.path("content").asText("") : oldElem.asText("");
                    ResumePrivacy.restore(oldContent, "", true);
                }
            }
        }
        target.set(key, next);
    }

    private static boolean isRichTextField(ModuleTypeEnum kind, String key) {
        if ("content".equals(key)) {
            return true;
        }
        return kind == ModuleTypeEnum.OPENSOURCE && "description".equals(key);
    }

    private static void ensureItemId(ObjectNode item) {
        String existing = item.path("id").asText("").trim();
        if (existing.isEmpty() || existing.length() > 64) {
            item.put("id", generateItemId());
        } else {
            item.put("id", existing);
        }
    }

    private static String generateItemId() {
        return "item-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static void validateModuleData(ModuleTypeEnum kind, ObjectNode moduleData) {
        try {
            Map<String, Object> asMap = MAPPER.convertValue(moduleData, MAP_TYPE);
            ModuleDocuments.validate(kind, asMap);
        } catch (BaseException ex) {
            throw new Correction("INVALID_SECTION");
        }
    }
}
