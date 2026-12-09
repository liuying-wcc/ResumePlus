package com.wcc.server.service;

import com.wcc.pojo.config.AdvicesConfig;
import com.wcc.pojo.config.DimensionScoreConfig;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 离线规则评分引擎（确定性、可单测）
 * <p>
 * 维度：完整度25% + 专业度20% + 量化度25% + 相关性15% + 排版15%
 */
@Component
public class RuleScoreEngine {

    private static final Set<String> STRONG_VERBS = Set.of(
            "主导", "负责", "优化", "实现", "设计", "搭建", "开发", "推动", "落地",
            "构建", "重构", "提升", "降低", "缩短", "带领", "引入", "攻克", "支撑",
            "从0到1", "上线", "部署", "维护");

    /** 量化指标：数字+单位 / 百分比 */
    private static final Pattern QUANT_PATTERN = Pattern.compile(
            "\\d+\\s*(%|万|亿|人|个|家|次|天|小时|分钟|倍|ms|QPS|TPS|GB|MB|TB|KV|行|接口|订单|用户|请求|系统|单)|\\d+%");

    /** 技能词典（相关性匹配） */
    private static final List<String> SKILLS = List.of(
            "Java", "Spring", "SpringBoot", "Spring Cloud", "MyBatis", "MySQL", "Redis",
            "Kafka", "RabbitMQ", "MongoDB", "Elasticsearch", "Docker", "K8s", "Kubernetes",
            "Linux", "Git", "Maven", "Vue", "React", "TypeScript", "JavaScript", "HTML",
            "CSS", "Node", "Flutter", "Python", "Go", "Golang", "C++", "PHP",
            "微服务", "分布式", "高并发", "消息队列", "Dubbo", "Nginx", "Netty", "多线程", "JVM", "算法");

    /** 评分结果 */
    @Data
    public static class ScoreResult {
        private final int totalScore;
        private final DimensionScoreConfig dimensionScore;
        private final AdvicesConfig advices;
    }

    public ScoreResult score(Map<String, Object> modules, String targetJob) {
        Map<String, Object> basic = asMap(modules.get("1"));
        List<?> work = asList(modules.get("2"), "items");
        List<?> edu = asList(modules.get("3"), "items");
        List<?> project = asList(modules.get("4"), "items");
        List<?> skill = asList(modules.get("5"), "items");

        Map<String, Object> scoringModules = new HashMap<>(modules);
        Map<String, Object> scoringBasic = new HashMap<>(basic);
        scoringBasic.remove("presentation");
        scoringBasic.remove("contentSchemaVersion");
        scoringModules.put("1", scoringBasic);
        // 排版数字不参与内容评分，迁移后的奖项也不能重复计入。
        Map<String, Object> honors = asMap(modules.get("8"));
        if (honors.containsKey("content")) {
            Map<String, Object> scoringEducation = new HashMap<>(asMap(modules.get("3")));
            scoringEducation.remove("honors");
            scoringModules.put("3", scoringEducation);
        }
        String allText = flatten(scoringModules);

        List<DimensionScoreConfig.Dimension> dims = new ArrayList<>();
        AdvicesConfig advices = new AdvicesConfig();

        dims.add(scoreCompleteness(basic, work, edu, project, skill, advices));
        dims.add(scoreProfessionalism(allText, advices));
        dims.add(scoreQuantification(allText, advices));
        dims.add(scoreRelevance(allText, targetJob, advices));
        dims.add(scoreTypography(basic, work, project, advices));

        int total = dims.stream().mapToInt(d -> d.getScore() * d.getWeight() / 100).sum();

        DimensionScoreConfig config = new DimensionScoreConfig();
        config.setDimensions(dims);
        return new ScoreResult(total, config, advices);
    }

    // ==================== 各维度 ====================

    private DimensionScoreConfig.Dimension scoreCompleteness(Map<String, Object> basic, List<?> work,
                                                            List<?> edu, List<?> project, List<?> skill,
                                                            AdvicesConfig advices) {
        int score = 100;
        List<String> details = new ArrayList<>();
        AdvicesConfig.Advice advice = null;

        // 基本信息必填字段
        String[][] basicFields = {
                {"name", "姓名"}, {"title", "求职意向"}, {"phone", "手机号"},
                {"email", "邮箱"}, {"summary", "个人简介"}
        };
        int filled = 0;
        for (String[] f : basicFields) {
            if (isFilled(basic.get(f[0]))) {
                filled++;
            } else {
                score -= 8;
                details.add("缺少" + f[1]);
                advice = advice("basic", "基本信息", "warning",
                        "缺少" + f[1], "请补全" + f[1] + "，提升简历完整度");
                addAdvice(advices, advice);
            }
        }
        // 内容模块
        String[][] modules = {{"work", "工作经历"}, {"edu", "教育经历"}, {"project", "项目经历"}, {"skill", "专业技能"}};
        List<?>[] lists = {work, edu, project, skill};
        for (int i = 0; i < modules.length; i++) {
            if (lists[i].isEmpty()) {
                score -= 8;
                details.add("未填写" + modules[i][1]);
                addAdvice(advices, advice("module", modules[i][1], "warning",
                        "未填写" + modules[i][1],
                        "补充" + modules[i][1] + "能让简历更有说服力"));
            }
        }
        if (filled >= 4 && work.isEmpty() == false) {
            details.add("基本字段齐全");
        }
        return dim("completeness", "完整度", 25, Math.max(0, score), details);
    }

    private DimensionScoreConfig.Dimension scoreProfessionalism(String text, AdvicesConfig advices) {
        int verbCount = 0;
        for (String v : STRONG_VERBS) {
            if (text.contains(v)) {
                verbCount++;
            }
        }
        int score = Math.min(100, verbCount * 20);
        if (verbCount < 3) {
            addAdvice(advices, advice("module", "工作/项目经历", "warning",
                    "强动词使用较少（检测到 " + verbCount + " 个）",
                    "描述多用「主导 / 优化 / 实现 / 搭建」等强动词开头，突出个人贡献"));
        }
        List<String> details = List.of("检测到强动词 " + verbCount + " 个");
        return dim("professionalism", "专业度", 20, score, details);
    }

    private DimensionScoreConfig.Dimension scoreQuantification(String text, AdvicesConfig advices) {
        java.util.regex.Matcher m = QUANT_PATTERN.matcher(text);
        int count = 0;
        while (m.find()) {
            count++;
        }
        int score = Math.min(100, count * 20);
        if (count < 2) {
            addAdvice(advices, advice("module", "工作/项目经历", "warning",
                    "量化指标较少（检测到 " + count + " 处）",
                    "补充可量化的成果，如「性能提升 30%」「服务 500+ 用户」"));
        }
        return dim("quantification", "量化度", 25, score, List.of("检测到量化指标 " + count + " 处"));
    }

    private DimensionScoreConfig.Dimension scoreRelevance(String text, String targetJob, AdvicesConfig advices) {
        if (targetJob == null || targetJob.isBlank()) {
            addAdvice(advices, advice("basic", "目标职位", "error",
                    "未填写目标职位",
                    "在简历元信息中填写目标职位，系统才能评估岗位匹配度"));
            return dim("relevance", "相关性", 15, 0,
                    List.of("缺少目标职位，无法评估匹配度"));
        }
        int matched = 0;
        List<String> hit = new ArrayList<>();
        for (String s : SKILLS) {
            if (text.contains(s)) {
                matched++;
                hit.add(s);
            }
        }
        int score = Math.min(100, matched * 20);
        if (matched < 3) {
            addAdvice(advices, advice("skill", "专业技能", "warning",
                    "与目标职位「" + targetJob + "」匹配的技能较少",
                    "补充目标岗位常用技术栈，提升关键词命中率"));
        }
        List<String> details = hit.isEmpty()
                ? List.of("未检测到常见技能关键词")
                : List.of("命中技能：" + String.join("、", hit));
        return dim("relevance", "相关性", 15, score, details);
    }

    private DimensionScoreConfig.Dimension scoreTypography(Map<String, Object> basic, List<?> work,
                                                           List<?> project, AdvicesConfig advices) {
        int score = 100;
        List<String> details = new ArrayList<>();

        // 超长段落
        String summary = str(basic.get("summary"));
        if (summary.length() > 200) {
            score -= 15;
            details.add("个人简介超过 200 字，建议精简");
            addAdvice(advices, advice("basic", "个人简介", "warning",
                    "简介过长（" + summary.length() + " 字）",
                    "建议精简到 2-3 句，突出核心优势"));
        }
        // 缺亮点的工作/项目
        int noHighlight = 0;
        for (Object o : work) {
            if (!hasList(o, "achievements")) {
                noHighlight++;
            }
        }
        for (Object o : project) {
            if (!hasList(o, "highlights")) {
                noHighlight++;
            }
        }
        if (noHighlight > 0) {
            score -= Math.min(30, noHighlight * 10);
            details.add(noHighlight + " 条经历缺少亮点列表");
            addAdvice(advices, advice("module", "工作/项目经历", "info",
                    noHighlight + " 条经历没有亮点",
                    "用「·」列表补充 2-3 条成果，比大段文字更易读"));
        }
        if (score == 100) {
            details.add("排版结构清晰");
        }
        return dim("typography", "排版", 15, Math.max(0, score), details);
    }

    // ==================== 工具方法 ====================

    private DimensionScoreConfig.Dimension dim(String code, String label, int weight, int score, List<String> details) {
        DimensionScoreConfig.Dimension d = new DimensionScoreConfig.Dimension();
        d.setCode(code);
        d.setLabel(label);
        d.setWeight(weight);
        d.setScore(score);
        d.setDetails(details);
        return d;
    }

    private void addAdvice(AdvicesConfig config, AdvicesConfig.Advice advice) {
        if (advice != null) {
            config.getAdvices().add(advice);
        }
    }

    private AdvicesConfig.Advice advice(String module, String moduleName, String level,
                                        String problem, String suggestion) {
        AdvicesConfig.Advice a = new AdvicesConfig.Advice();
        a.setModule(module);
        a.setModuleName(moduleName);
        a.setLevel(level);
        a.setProblem(problem);
        a.setSuggestion(suggestion);
        return a;
    }

    private boolean isFilled(Object o) {
        return o != null && !String.valueOf(o).isBlank();
    }

    private boolean hasList(Object item, String key) {
        if (item instanceof Map<?, ?> m) {
            Object v = m.get(key);
            return v instanceof List<?> l && !l.isEmpty();
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private List<?> asList(Object module, String key) {
        if (module instanceof Map<?, ?> m && m.get(key) instanceof List<?> l) {
            return l;
        }
        return List.of();
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    /** 递归收集所有模块的文本内容 */
    private String flatten(Map<String, Object> modules) {
        StringBuilder sb = new StringBuilder();
        collect(modules, sb);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private void collect(Object o, StringBuilder sb) {
        if (o instanceof Map<?, ?> m) {
            for (Object v : m.values()) {
                collect(v, sb);
            }
        } else if (o instanceof List<?> l) {
            for (Object v : l) {
                collect(v, sb);
            }
        } else if (o != null) {
            sb.append(o).append(' ');
        }
    }
}
