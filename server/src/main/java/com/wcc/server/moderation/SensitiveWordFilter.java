package com.wcc.server.moderation;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 敏感词过滤器（DFA 字典树）
 * <p>
 * 命中词替换为 ***。词库为演示内置，可扩展为数据库维护。
 */
@Component
public class SensitiveWordFilter {

    /** 演示词库 */
    private static final String[] SENSITIVE_WORDS = {
            "傻逼", "垃圾", "废物", "滚蛋", "脑残", "白痴", "他妈", "操你", "去死"
    };

    private static final char REPLACEMENT = '*';
    private static final char END_MARK = '\0';

    private final Map<Character, Object> root = new HashMap<>();

    public SensitiveWordFilter() {
        for (String word : SENSITIVE_WORDS) {
            addWord(word);
        }
    }

    private void addWord(String word) {
        Map<Character, Object> node = root;
        for (char c : word.toCharArray()) {
            node.computeIfAbsent(c, k -> new HashMap<Character, Object>());
            @SuppressWarnings("unchecked")
            Map<Character, Object> next = (Map<Character, Object>) node.get(c);
            node = next;
        }
        node.put(END_MARK, Boolean.TRUE);
    }

    /**
     * 过滤敏感词 → 替换为 ***
     */
    public String filter(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text);
        int i = 0;
        while (i < sb.length()) {
            int end = match(sb, i);
            if (end > i) {
                for (int j = i; j < end; j++) {
                    sb.setCharAt(j, REPLACEMENT);
                }
                i = end;
            } else {
                i++;
            }
        }
        return sb.toString();
    }

    /**
     * 从 start 开始匹配最长敏感词，返回匹配结束位置（不含），无匹配返回 -1
     */
    private int match(StringBuilder sb, int start) {
        Object first = root.get(sb.charAt(start));
        if (first == null) {
            return -1;
        }
        @SuppressWarnings("unchecked")
        Map<Character, Object> node = (Map<Character, Object>) first;
        int lastMatchEnd = -1;
        if (node.containsKey(END_MARK)) {
            lastMatchEnd = start + 1;
        }
        int i = start + 1;
        while (i < sb.length()) {
            Object next = node.get(sb.charAt(i));
            if (next == null) {
                break;
            }
            @SuppressWarnings("unchecked")
            Map<Character, Object> child = (Map<Character, Object>) next;
            if (child.containsKey(END_MARK)) {
                lastMatchEnd = i + 1;
            }
            node = child;
            i++;
        }
        return lastMatchEnd;
    }
}
