package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;

/** 按模块 ID 比较实际内容，插入和删除引起的顺序偏移不产生额外卡片。 */
record ResumeChange(String operation, String contentId, Integer moduleType, ObjectNode payload) {
    private static ObjectNode headerChanges(JsonNode previous, JsonNode body) {
        // 修改意向不应更改用户后来设置的隐藏状态，隐藏抬头也不应覆盖意向。
        var changes = JsonNodeFactory.instance.objectNode();
        if (!body.path("intent").equals(previous.path("intent"))) changes.set("intent",body.get("intent"));
        if (body.path("headerHidden").asBoolean() != previous.path("headerHidden").asBoolean())
            changes.put("headerHidden",body.path("headerHidden").asBoolean());
        return changes;
    }

    private static Map<String,JsonNode> rows(JsonNode doc) {
        var result = new LinkedHashMap<String,JsonNode>();
        for (var row : doc.path("content")) result.put(row.path("id").asText(),row);
        return result;
    }

    static List<ResumeChange> diff(JsonNode original, JsonNode edited) {
        var before = rows(original);
        var after = rows(edited);
        var changes = new ArrayList<ResumeChange>();
        var common = new ArrayList<String>();
        int position = 0;
        for (var entry : after.entrySet()) {
            String id = entry.getKey();
            var row = entry.getValue();
            int type = row.path("moduleType").asInt();
            var previous = before.get(id);
            var payload = JsonNodeFactory.instance.objectNode();
            JsonNode body = row.path("moduleData");
            if (previous == null) {
                payload.set("moduleData",body);
                changes.add(new ResumeChange("ADD",null,type,payload.put("position",position)));
            } else {
                if (type != 1) common.add(id);
                var old = previous.path("moduleData");
                if (!old.equals(body)) {
                    var data = type == 1 ? headerChanges(old,body) : body;
                    if (type != 1 || !data.isEmpty()) {
                        payload.set("moduleData",data);
                        changes.add(new ResumeChange("UPDATE",id,type,payload));
                    }
                }
            }
            if (type != 1) position++;
        }
        var oldOrder = new ArrayList<String>();
        before.forEach((id,row) -> {
            int type = row.path("moduleType").asInt();
            if (!after.containsKey(id)) changes.add(new ResumeChange("DELETE",id,type,JsonNodeFactory.instance.objectNode()));
            else if (type != 1) oldOrder.add(id);
        });
        if (!oldOrder.equals(common)) {
            var payload = JsonNodeFactory.instance.objectNode();
            var order = payload.putArray("order");
            common.forEach(order::add);
            changes.add(new ResumeChange("REORDER",null,null,payload));
        }
        return changes;
    }
}
