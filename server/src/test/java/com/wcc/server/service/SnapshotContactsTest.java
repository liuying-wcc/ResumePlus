package com.wcc.server.service;

import com.wcc.server.utils.SnapshotContacts;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotContactsTest {
    @Test void redactsAllModulesAndLinksWithoutChangingSource() {
        Map<String, Object> basic = new LinkedHashMap<>(Map.of("phone", "13812345678", "email", "test@example.test", "address", "上海市测试路99号", "city", "上海"));
        Map<String, Object> source = Map.of("schemaVersion", 2, "content", List.of(
                Map.of("moduleType", 1, "moduleData", basic),
                Map.of("moduleType", 1, "moduleData", Map.of("phone", "123")),
                Map.of("moduleType", 6, "moduleData", Map.of("content", "<a href='tel:13812345678'>138-1234-5678</a> 上海市测试路99号，短号码123；%31%33%38%31%32%33%34%35%36%37%38"))));
        Map<String, Object> result = SnapshotContacts.sanitize(source, true, 1);
        String text = result.toString();
        assertFalse(text.contains("13812345678"));
        assertFalse(text.contains("138-1234-5678"));
        assertFalse(text.contains("%31%33%38"));
        assertFalse(text.contains("tel:"));
        assertFalse(text.contains("上海市测试路99号"));
        assertFalse(text.contains("123"));
        assertTrue(text.contains("test@example.test"));
        assertTrue(text.contains("上海"));
        assertEquals("13812345678", basic.get("phone"));
        assertEquals("上海市测试路99号", basic.get("address"));
    }

    @Test void supportsLegacySnapshotsAndUnknownShortNumbers() {
        var source = Map.<String, Object>of("1", Map.of("phone", "12", "address", "秘密地址"), "6", Map.of("content", "12 秘密地址"));
        var result = SnapshotContacts.sanitize(source, true, 0).toString();
        assertFalse(result.contains("12"));
        assertFalse(result.contains("秘密地址"));
    }

    @Test void allowedContactsArePreservedInIndependentCopy() {
        var source = Map.<String, Object>of("1", Map.of("phone", "13812345678", "address", "测试地址"));
        var result = SnapshotContacts.sanitize(source, false, 2);
        assertEquals(source, result);
        assertNotSame(source, result);
        assertNotSame(source.get("1"), result.get("1"));
    }
}
