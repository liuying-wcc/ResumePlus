package com.wcc.server.utils;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 正式简历模块文档校验与打包器（路线 B 九大标准模块 + CUSTOM）。
 * 强校验容器与字段类型、拒绝旧 6 模块或废弃字段（如 BASIC.location、presentation.sectionOrder、
 * 旧 SKILL.category/skills、旧 HONORS 单字符串 content），同时容忍自动保存过程中的空白草稿项。
 */
public final class ModuleDocuments {

    private static final Pattern PHOTO_URL_PATTERN =
            Pattern.compile("^/uploads/resume-photos/[a-f0-9-]+\\.png$");
    private static final Set<String> PRESENTATION_KEYS =
            Set.of("fontSize", "lineHeight", "sectionGap", "pageMargins");
    private static final Set<String> INTENT_KEYS =
            Set.of("status", "city", "position", "salary");
    private static final Set<String> BASIC_STRING_KEYS =
            Set.of("name", "city", "phone", "email", "photoUrl", "language");

    private ModuleDocuments() {
    }

    /** 仅校验现行路线 B 正文结构，不补全、不迁移、不静默丢弃旧容器。 */
    public static void validate(ModuleTypeEnum type, Map<String, Object> data) {
        if (type == null || data == null) throw unsupported();
        switch (type) {
            case BASIC -> validateBasic(data);
            case CUSTOM -> validateCustom(data);
            case SUMMARY, SKILL, HONORS -> validateRichList(data);
            case EDU -> validateEducation(data);
            case WORK, INTERN -> validateExperience(data);
            case PROJECT -> validateProject(data);
            case OPENSOURCE -> validateOpensource(data);
        }
    }

    private static void validateBasic(Map<String, Object> data) {
        if (data.containsKey("location")) throw unsupported();
        for (String key : BASIC_STRING_KEYS) {
            Object val = data.get(key);
            if (val != null && !(val instanceof String)) throw unsupported();
        }
        Object photoUrl = data.get("photoUrl");
        if (photoUrl instanceof String s && !s.isEmpty() && !PHOTO_URL_PATTERN.matcher(s).matches()) {
            throw unsupported();
        }
        Object hidden = data.get("headerHidden");
        if (hidden != null && !(hidden instanceof Boolean)) throw unsupported();

        Object intent = data.get("intent");
        if (intent != null) {
            if (!(intent instanceof Map<?, ?> map)) throw unsupported();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String k) || !INTENT_KEYS.contains(k)) throw unsupported();
                if (entry.getValue() != null && !(entry.getValue() instanceof String)) throw unsupported();
            }
        }

        Object presentation = data.get("presentation");
        if (presentation != null) {
            if (!(presentation instanceof Map<?, ?> map) || map.containsKey("sectionOrder")) throw unsupported();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String k) || !PRESENTATION_KEYS.contains(k)) throw unsupported();
                Object v = entry.getValue();
                if (v == null) continue;
                switch (k) {
                    case "fontSize", "sectionGap" -> {
                        if (!(v instanceof String) && !(v instanceof Number)) throw unsupported();
                    }
                    case "lineHeight" -> {
                        if (!(v instanceof Number)) throw unsupported();
                    }
                    case "pageMargins" -> {
                        if (!(v instanceof Map<?, ?>) && !(v instanceof String) && !(v instanceof Number)) {
                            throw unsupported();
                        }
                    }
                    default -> throw unsupported();
                }
            }
        }
    }

    private static void validateCustom(Map<String, Object> data) {
        if (data.containsKey("items")) throw unsupported();
        if (data.containsKey("title") && data.get("title") != null && !(data.get("title") instanceof String)) {
            throw unsupported();
        }
        if (data.containsKey("content") && data.get("content") != null && !(data.get("content") instanceof String)) {
            throw unsupported();
        }
    }

    private static List<Map<?, ?>> requireItems(Map<String, Object> data) {
        if (data.containsKey("content") || !(data.get("items") instanceof List<?> list)) {
            throw unsupported();
        }
        List<Map<?, ?>> items = new ArrayList<>(list.size());
        for (Object value : list) {
            if (!(value instanceof Map<?, ?> map)) throw unsupported();
            items.add(map);
        }
        return items;
    }

    private static void validateRichList(Map<String, Object> data) {
        for (Map<?, ?> item : requireItems(data)) {
            if (item.containsKey("category") || item.containsKey("skills")) throw unsupported();
            if (!(item.get("content") instanceof String)) throw unsupported();
            Object id = item.get("id");
            if (id != null && !(id instanceof String)) throw unsupported();
        }
    }

    private static void validateEducation(Map<String, Object> data) {
        for (Map<?, ?> item : requireItems(data)) {
            checkOptionalStrings(item, "school", "major", "degree", "studyType",
                    "startDate", "endDate", "gpa", "rank", "courses");
            checkOptionalBoolean(item, "expectedGraduation");
        }
    }

    private static void validateExperience(Map<String, Object> data) {
        for (Map<?, ?> item : requireItems(data)) {
            if (item.containsKey("position")) throw unsupported();
            checkOptionalStrings(item, "company", "role", "department", "startDate", "endDate");
            checkOptionalBoolean(item, "isCurrent");
            checkOptionalStringList(item.get("techStack"));
            checkOptionalBullets(item.get("bullets"));
        }
    }

    private static void validateProject(Map<String, Object> data) {
        for (Map<?, ?> item : requireItems(data)) {
            checkOptionalStrings(item, "name", "role", "startDate", "endDate", "link", "description");
            checkOptionalBoolean(item, "isCurrent");
            checkOptionalStringList(item.get("techStack"));
            checkOptionalBullets(item.get("highlights"));
        }
    }

    private static void validateOpensource(Map<String, Object> data) {
        for (Map<?, ?> item : requireItems(data)) {
            checkOptionalStrings(item, "projectName", "date", "projectUrl", "contributionUrl", "description");
        }
    }

    private static void checkOptionalStrings(Map<?, ?> item, String... keys) {
        for (String key : keys) {
            Object val = item.get(key);
            if (val != null && !(val instanceof String)) throw unsupported();
        }
    }

    private static void checkOptionalBoolean(Map<?, ?> item, String key) {
        Object val = item.get(key);
        if (val != null && !(val instanceof Boolean)) throw unsupported();
    }

    private static void checkOptionalStringList(Object raw) {
        if (raw == null) return;
        if (!(raw instanceof List<?> list)) throw unsupported();
        for (Object item : list) {
            if (!(item instanceof String)) throw unsupported();
        }
    }

    private static void checkOptionalBullets(Object raw) {
        if (raw == null) return;
        if (!(raw instanceof List<?> list)) throw unsupported();
        for (Object entry : list) {
            if (!(entry instanceof Map<?, ?> map)) throw unsupported();
            Object id = map.get("id");
            if (id != null && !(id instanceof String)) throw unsupported();
            Object content = map.get("content");
            if (content != null && !(content instanceof String)) throw unsupported();
        }
    }

    private static BaseException unsupported() {
        return new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的简历正文格式，请核对数据；未执行转换或保存");
    }

    public static Map<String, Object> pack(List<ResumeContent> rows) {
        List<Map<String, Object>> content = new ArrayList<>();
        rows.stream()
                .filter(r -> r.getIsDeleted() == 0)
                .sorted(Comparator.comparing(ResumeContent::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(ResumeContent::getId))
                .forEach(r -> {
                    validate(r.getModuleType(), r.getModuleData());
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", r.getId());
                    item.put("moduleType", r.getModuleType().getCode());
                    item.put("moduleData", new LinkedHashMap<>(r.getModuleData() == null ? Map.of() : r.getModuleData()));
                    item.put("sortOrder", r.getSortOrder());
                    content.add(item);
                });
        return Map.of("content", content);
    }

    public static Map<String, Object> pack(List<ResumeContent> rows, String language) {
        Map<String, Object> document = pack(rows);
        Map<String, Object> basic = basic(document);
        // 导出不传递已隐藏的个人信息；上面的 pack(rows) 保留完整数据供编辑使用。
        if (Boolean.TRUE.equals(basic.get("headerHidden"))) {
            basic.keySet().retainAll(Set.of("headerHidden", "presentation"));
        }
        if (!basic.isEmpty()) {
            basic.put("language", language == null ? "zh-CN" : language);
        }
        return document;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> basic(Map<String, Object> document) {
        if (document == null) return Map.of();
        if (document.get("content") instanceof List<?> rows) {
            for (Object value : rows) {
                if (value instanceof Map<?, ?> row
                        && row.get("moduleType") instanceof Number type
                        && type.intValue() == ModuleTypeEnum.BASIC.getCode()) {
                    return row.get("moduleData") instanceof Map<?, ?> data
                            ? (Map<String, Object>) data
                            : Map.of();
                }
            }
            return Map.of();
        }
        return Map.of();
    }
}
