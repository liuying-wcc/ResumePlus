package com.wcc.server.service.impl;

import com.wcc.pojo.vo.PolishVO;
import com.wcc.server.service.AiPolishService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 规则模板润色：缺失强动词则补强动词开头，附量化/STAR 等改进建议
 */
@Service
public class AiPolishServiceImpl implements AiPolishService {

    private static final Set<String> STRONG_VERBS = Set.of(
            "主导", "负责", "优化", "实现", "设计", "搭建", "开发", "推动", "落地",
            "构建", "重构", "提升", "降低", "缩短", "带领", "引入", "攻克");

    private static final Pattern QUANT_PATTERN = Pattern.compile(
            "\\d+\\s*(%|万|亿|人|个|家|次|天|小时|分钟|倍|ms|QPS|TPS)|\\d+%");

    @Override
    public PolishVO polish(String text) {
        String t = text == null ? "" : text.trim();
        List<String> suggestions = new ArrayList<>();
        String polished = t;

        boolean startsWithVerb = STRONG_VERBS.stream().anyMatch(t::startsWith);
        boolean hasVerb = STRONG_VERBS.stream().anyMatch(t::contains);

        if (t.isEmpty()) {
            return PolishVO.builder()
                    .polished("")
                    .suggestions(List.of("请输入需要润色的文本"))
                    .build();
        }
        if (!startsWithVerb) {
            polished = "主导" + t;
            suggestions.add("已用强动词「主导」开头，突出个人贡献");
        } else if (!hasVerb) {
            suggestions.add("描述缺少动作动词，建议使用「主导/优化/实现」");
        }
        if (!QUANT_PATTERN.matcher(t).find()) {
            suggestions.add("建议补充量化指标（如：效率提升 30%、服务 500+ 用户）");
        }
        if (t.length() < 15) {
            suggestions.add("描述过短，建议按 STAR 法则（情境-任务-行动-结果）展开");
        }
        if (suggestions.isEmpty()) {
            suggestions.add("内容已较完善，可继续保持");
        }
        return PolishVO.builder().polished(polished).suggestions(suggestions).build();
    }
}
