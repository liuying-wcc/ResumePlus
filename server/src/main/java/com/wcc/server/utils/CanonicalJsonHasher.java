package com.wcc.server.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.pojo.enums.ModuleTypeEnum;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeMap;

/**
 * 确定性规范化 JSON SHA-256 哈希工具。
 * 递归按对象键字典序序列化，避免 MySQL JSON 列内部重排键序导致 AI 建议基线误报 409。
 */
public final class CanonicalJsonHasher {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> BASIC_INTENT_KEYS = List.of("city", "position", "salary", "status");

    private CanonicalJsonHasher() {
    }

    /**
     * 计算单个简历模块的内容基线哈希（64 位小写 SHA-256）。
     * 对 BASIC 仅纳入 AI 可读写的 intent 与 headerHidden，避免修改手机号/邮箱/照片误令求职意向建议过期。
     */
    public static String hashModule(ModuleTypeEnum type, JsonNode moduleData) {
        JsonNode source = moduleData == null || moduleData.isNull()
                ? JsonNodeFactory.instance.objectNode()
                : moduleData;
        JsonNode target = type == ModuleTypeEnum.BASIC
                ? canonicalBasic(source)
                : canonicalize(source);
        return sha256(serialize(target));
    }

    /** 计算除 BASIC 外的正文模块 ID 顺序基线哈希（64 位小写 SHA-256），供 ADD / REORDER 建议校验。 */
    public static String hashOrder(List<Long> orderedContentIds) {
        ArrayNode array = JsonNodeFactory.instance.arrayNode();
        if (orderedContentIds != null) {
            for (Long id : orderedContentIds) {
                if (id != null) {
                    array.add(id.toString());
                }
            }
        }
        return sha256(serialize(array));
    }

    private static ObjectNode canonicalBasic(JsonNode data) {
        ObjectNode root = JsonNodeFactory.instance.objectNode();
        root.put("headerHidden", data.path("headerHidden").asBoolean(false));
        ObjectNode intentNode = JsonNodeFactory.instance.objectNode();
        JsonNode rawIntent = data.path("intent");
        for (String key : BASIC_INTENT_KEYS) {
            JsonNode value = rawIntent.path(key);
            intentNode.put(key, value.isTextual() ? value.asText("") : "");
        }
        root.set("intent", intentNode);
        return root;
    }

    private static JsonNode canonicalize(JsonNode node) {
        if (node == null || node.isNull()) {
            return JsonNodeFactory.instance.nullNode();
        }
        if (node.isObject()) {
            TreeMap<String, JsonNode> sorted = new TreeMap<>();
            node.fields().forEachRemaining(entry -> {
                JsonNode val = entry.getValue();
                if (val != null && !val.isNull()) {
                    sorted.put(entry.getKey(), canonicalize(val));
                }
            });
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            sorted.forEach(out::set);
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            for (JsonNode elem : node) {
                out.add(canonicalize(elem));
            }
            return out;
        }
        return node;
    }

    private static String serialize(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("规范化 JSON 序列化失败", e);
        }
    }

    private static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
