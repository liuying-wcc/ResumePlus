package com.wcc.server.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RuleScoreEngineTest {

    private final RuleScoreEngine engine = new RuleScoreEngine();

    /** 完整且优质的简历模块数据 */
    private Map<String, Object> goodModules() {
        Map<String, Object> modules = new HashMap<>();
        modules.put("1", Map.of(
                "name", "张三", "title", "Java开发工程师", "phone", "13800138000",
                "email", "zhangsan@example.com", "summary", "5年后端开发经验，擅长高并发系统设计"));
        modules.put("2", Map.of("items", List.of(Map.of(
                "company", "某科技公司", "position", "Java开发",
                "description", "主导核心交易系统开发，优化接口性能，QPS从1000提升到5000",
                "achievements", List.of("支撑100万+订单量", "将响应时间降低40%")))));
        modules.put("3", Map.of("items", List.of(Map.of(
                "school", "某大学", "major", "计算机科学", "degree", "本科"))));
        modules.put("4", Map.of("items", List.of(Map.of(
                "name", "高并发网关", "role", "核心开发",
                "techStack", List.of("Spring Boot", "Redis", "Kafka"),
                "highlights", List.of("搭建网关支撑10万+并发")))));
        modules.put("5", Map.of("items", List.of(Map.of(
                "category", "后端",
                "skills", List.of(
                        Map.of("name", "Spring Boot", "level", 5),
                        Map.of("name", "Redis", "level", 4))))));
        return modules;
    }

    /** 几乎为空的简历 */
    private Map<String, Object> emptyModules() {
        Map<String, Object> modules = new HashMap<>();
        modules.put("1", Map.of());
        modules.put("2", Map.of());
        modules.put("3", Map.of());
        modules.put("4", Map.of());
        modules.put("5", Map.of());
        return modules;
    }

    @Test
    void emptyResume_lowScore_andHasAdvices() {
        RuleScoreEngine.ScoreResult result = engine.score(emptyModules(), "Java开发");
        assertTrue(result.getTotalScore() < 40, "空简历分数应很低，实际 " + result.getTotalScore());
        assertEquals(5, result.getDimensionScore().getDimensions().size());
        assertFalse(result.getAdvices().getAdvices().isEmpty(), "空简历应有建议");
    }

    @Test
    void goodResume_highScore() {
        RuleScoreEngine.ScoreResult result = engine.score(goodModules(), "Java开发工程师");
        assertTrue(result.getTotalScore() >= 70, "优质简历分数应较高，实际 " + result.getTotalScore());
    }

    @Test
    void missingTargetJob_relevanceZero() {
        RuleScoreEngine.ScoreResult result = engine.score(goodModules(), null);
        var relevance = result.getDimensionScore().getDimensions().stream()
                .filter(d -> "relevance".equals(d.getCode()))
                .findFirst().orElseThrow();
        assertEquals(0, relevance.getScore(), "无目标职位时相关性应为 0");
    }

    @Test
    void emptyModules_targetJobBlank_lowScore() {
        RuleScoreEngine.ScoreResult result = engine.score(emptyModules(), "");
        assertTrue(result.getTotalScore() <= 30, "空简历无目标职位分数应很低，实际 " + result.getTotalScore());
    }

    @Test
    void dimensions_sumWithinBounds() {
        RuleScoreEngine.ScoreResult result = engine.score(goodModules(), "Java开发工程师");
        int total = result.getDimensionScore().getDimensions().stream()
                .mapToInt(d -> d.getScore() * d.getWeight() / 100).sum();
        assertEquals(result.getTotalScore(), total, "总分应等于各维度加权和");
        for (var d : result.getDimensionScore().getDimensions()) {
            assertTrue(d.getScore() >= 0 && d.getScore() <= 100, "维度分数应在 0-100");
        }
    }

    @Test
    void polish_service_returnsSuggestions() {
        com.wcc.server.service.impl.AiPolishServiceImpl polishService = new com.wcc.server.service.impl.AiPolishServiceImpl();
        var vo = polishService.polish("负责日常开发工作");
        assertNotNull(vo.getPolished());
        assertFalse(vo.getSuggestions().isEmpty());
    }
}
