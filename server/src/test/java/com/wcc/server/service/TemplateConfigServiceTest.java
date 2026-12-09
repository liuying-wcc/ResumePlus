package com.wcc.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.config.ResumeStyleConfig;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TemplateConfigServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void obsoleteSkillStyleIsIgnoredInSavedTemplates() throws Exception {
        var source = mapper.readValue("{\"skillStyle\":\"levels\"}", ResumeStyleConfig.class);
        var normalized = new TemplateConfigService(mapper).normalize(source);
        assertFalse(mapper.valueToTree(normalized).has("skillStyle"));
    }

    @Test
    void catalogPresetsRetainAllModulesAndExtensionOptions() throws Exception {
        var validator = new TemplateConfigService(mapper);
        try (var stream = getClass().getResourceAsStream("/templates/catalog.json")) {
            var catalog = mapper.readTree(stream);
            assertTrue(catalog.path("templates").size() >= 8);
            for (var preset : catalog.path("templates")) {
                ObjectNode config = catalog.path("defaults").deepCopy();
                TemplateConfigService.merge(config, preset.path("config"));
                ResumeStyleConfig result = validator.normalize(mapper.treeToValue(config, ResumeStyleConfig.class));
                Set<Integer> assigned = new HashSet<>(result.getRegions().get("main"));
                assigned.addAll(result.getRegions().get("sidebar"));
                assertEquals(Set.of(2, 3, 4, 5, 6, 8), assigned);
                assertTrue(result.getRegions().get("sidebar").isEmpty());
                assertEquals(result.getSectionOrder(), result.getRegions().get("main"));
            }
        }
        var config = new ResumeStyleConfig();
        config.setOptions(Map.of("futureOption", Map.of("enabled", true)));
        assertEquals(config.getOptions(), new TemplateConfigService(mapper).normalize(config).getOptions());
    }

    @Test
    void malformedVersionLayoutAndModuleAssignmentsAreRejected() throws Exception {
        var validator = new TemplateConfigService(mapper);
        var config = new ResumeStyleConfig();
        config.setSchemaVersion(99);
        assertThrows(BaseException.class, () -> validator.normalize(config));
        config.setSchemaVersion(1);
        config.setLayoutType("unknown");
        assertThrows(BaseException.class, () -> validator.normalize(config));
        config.setLayoutType("single");
        config.setSectionOrder(List.of(3, 3));
        assertThrows(BaseException.class, () -> validator.normalize(config));
        config.setSectionOrder(List.of(3));
        config.setRegions(Map.of("sidebar", List.of(3), "main", List.of(3)));
        assertThrows(BaseException.class, () -> validator.normalize(config));
    }

    @Test
    void defaultsAndPartialOrderRemainCompleteWithoutMutatingSource() throws Exception {
        var config = new ResumeStyleConfig();
        config.setSectionOrder(List.of(3));
        var normalized = new TemplateConfigService(mapper).normalize(config);
        assertEquals(List.of(3, 2, 4, 5, 6, 8), normalized.getSectionOrder());
        assertEquals(List.of(3), config.getSectionOrder());
        assertEquals(1, new TemplateConfigService(mapper).normalize(null).getSchemaVersion());
    }
}
