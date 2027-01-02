package com.wcc.server.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.pojo.enums.ModuleTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class CanonicalJsonHasherTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void hashModuleIsInvariantToObjectKeyOrderAndNullFields() throws Exception {
        JsonNode a = JSON.readTree("""
                {"items":[{"role":"后端","company":"星尘","techStack":["Java","Redis"],"extra":null}]}
                """);
        JsonNode b = JSON.readTree("""
                {"items":[{"techStack":["Java","Redis"],"company":"星尘","role":"后端"}]}
                """);
        String h1 = CanonicalJsonHasher.hashModule(ModuleTypeEnum.WORK, a);
        String h2 = CanonicalJsonHasher.hashModule(ModuleTypeEnum.WORK, b);
        assertEquals(64, h1.length());
        assertEquals(h1, h2);
    }

    @Test
    void hashBasicIgnoresPrivateContactAndPresentationChanges() throws Exception {
        JsonNode before = JSON.readTree("""
                {
                  "name":"张三","city":"上海","phone":"13800138000","email":"a@example.com",
                  "photoUrl":"","headerHidden":false,
                  "intent":{"position":"Java 后端","city":"上海","salary":"25-35K","status":"在职"},
                  "presentation":{"fontSize":"14px"}
                }
                """);
        JsonNode phoneEdited = JSON.readTree("""
                {
                  "name":"李四","city":"北京","phone":"13999999999","email":"b@example.com",
                  "photoUrl":"/uploads/resume-photos/11111111-1111-1111-1111-111111111111.png","headerHidden":false,
                  "intent":{"status":"在职","salary":"25-35K","city":"上海","position":"Java 后端"},
                  "presentation":{"fontSize":"15px","lineHeight":1.6}
                }
                """);
        JsonNode intentEdited = JSON.readTree("""
                {
                  "name":"张三","phone":"13800138000","headerHidden":false,
                  "intent":{"position":"架构师","city":"上海","salary":"25-35K","status":"在职"}
                }
                """);
        assertEquals(
                CanonicalJsonHasher.hashModule(ModuleTypeEnum.BASIC, before),
                CanonicalJsonHasher.hashModule(ModuleTypeEnum.BASIC, phoneEdited));
        assertNotEquals(
                CanonicalJsonHasher.hashModule(ModuleTypeEnum.BASIC, before),
                CanonicalJsonHasher.hashModule(ModuleTypeEnum.BASIC, intentEdited));
    }

    @Test
    void hashOrderDetectsReordering() {
        String h1 = CanonicalJsonHasher.hashOrder(List.of(10L, 20L, 30L));
        String h2 = CanonicalJsonHasher.hashOrder(List.of(10L, 30L, 20L));
        assertEquals(64, h1.length());
        assertNotEquals(h1, h2);
    }
}
