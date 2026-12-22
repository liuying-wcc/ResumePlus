package com.wcc.server.utils;

import com.wcc.pojo.entity.ResumeContent;
import java.util.*;

/** Versioned module documents. Historical snapshots remain immutable. */
public final class ModuleDocuments {
    private ModuleDocuments() {}
    public static Map<String,Object> pack(List<ResumeContent> rows) {
        List<Map<String,Object>> content = new ArrayList<>();
        rows.stream().filter(r -> r.getIsDeleted() == 0)
            .sorted(Comparator.comparing(ResumeContent::getSortOrder, Comparator.nullsLast(Integer::compareTo)).thenComparing(ResumeContent::getId))
            .forEach(r -> {
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id", r.getId()); item.put("moduleType", r.getModuleType().getCode());
                item.put("moduleData", new LinkedHashMap<>(r.getModuleData() == null ? Map.of() : r.getModuleData())); item.put("sortOrder", r.getSortOrder());
                content.add(item);
            });
        return Map.of("schemaVersion", 2, "content", content);
    }
    public static Map<String,Object> pack(List<ResumeContent> rows, String language) {
        Map<String,Object> document = pack(rows);
        Map<String,Object> basic = basic(document);
        // Shares, exports and application snapshots must not transmit hidden identity fields.
        // The private pack(rows) snapshot above retains them for editing and version restoration.
        if (Boolean.TRUE.equals(basic.get("headerHidden")))
            basic.keySet().retainAll(Set.of("headerHidden","presentation","contentSchemaVersion"));
        if (!basic.isEmpty()) basic.put("language", language == null ? "zh-CN" : language);
        return document;
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> basic(Map<String,Object> document) {
        if (document == null) return Map.of();
        if (document.get("content") instanceof List<?> rows) {
            for (Object value : rows) if (value instanceof Map<?,?> row && row.get("moduleType") instanceof Number type && type.intValue()==1)
                return row.get("moduleData") instanceof Map<?,?> data ? (Map<String,Object>) data : Map.of();
            return Map.of();
        }
        return document.get("1") instanceof Map<?,?> data ? (Map<String,Object>) data : Map.of();
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> scoring(Map<String,Object> document) {
        if (!(document.get("content") instanceof List<?> rows)) return document;
        Map<String,Object> result = new LinkedHashMap<>();
        for (Object value : rows) if (value instanceof Map<?,?> row) {
            String type = String.valueOf(row.get("moduleType"));
            result.put(type.equals("6") ? "custom:" + row.get("id") : type, row.get("moduleData"));
        }
        return result;
    }
}
