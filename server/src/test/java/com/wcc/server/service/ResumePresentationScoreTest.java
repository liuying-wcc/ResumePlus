package com.wcc.server.service;

import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumePresentationScoreTest {
    @Test
    void typographyAndLegacyHonorsDoNotChangeContentScore() {
        var engine = new RuleScoreEngine();
        Map<String, Object> modules = new HashMap<>();
        modules.put("1", Map.of("name", "示例"));
        String honors = "数学建模竞赛 30% 500+ 100人";
        modules.put("3", Map.of("honors", honors));
        var before = engine.score(modules, "Java");

        modules.put("8", Map.of("content", honors));
        modules.put("1", Map.of("name", "示例", "contentSchemaVersion", 2, "presentation", Map.of("fontSize", "18pt", "sectionGap", "32px", "sidebarWidth", "30%")));
        var after = engine.score(modules, "Java");
        assertEquals(before.getTotalScore(), after.getTotalScore());
        assertEquals(before.getDimensionScore(), after.getDimensionScore());
        assertTrue(((Map<?, ?>) modules.get("1")).containsKey("presentation"));
        assertTrue(((Map<?, ?>) modules.get("3")).containsKey("honors"));
    }
}
