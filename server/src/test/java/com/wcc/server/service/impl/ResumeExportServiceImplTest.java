package com.wcc.server.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.utils.ModuleDocuments;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumeExportServiceImplTest {

    @Test
    void packedModulesWithLongAndDecimalSerializeCleanlyToJsonString() throws Exception {
        ResumeContent row = ResumeContent.builder()
                .id(36L)
                .resumeId(9L)
                .moduleType(ModuleTypeEnum.BASIC)
                .sortOrder(0)
                .isDeleted((byte) 0)
                .moduleData(Map.of(
                        "name", "测试用户",
                        "presentation", Map.of("lineHeight", new BigDecimal("1.5"))
                ))
                .build();

        Map<String, Object> modules = ModuleDocuments.pack(List.of(row), "zh-CN");
        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.writeValueAsString(Map.of("modules", modules));
        var parsed = mapper.readTree(json);

        assertEquals(2, parsed.at("/modules/schemaVersion").asInt());
        assertEquals(36L, parsed.at("/modules/content/0/id").asLong());
        assertEquals("测试用户", parsed.at("/modules/content/0/moduleData/name").asText());
        assertTrue(parsed.at("/modules/content/0/moduleData/presentation/lineHeight").isNumber());
    }
}
