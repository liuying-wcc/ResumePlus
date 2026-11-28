package com.wcc.server.utils;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ResumeRichTextUtils {
    private static final Set<String> TAGS = Set.of(
            "p", "div", "span", "br", "b", "strong", "i", "em", "u", "s",
            "ul", "ol", "li", "a", "blockquote");
    private static final Pattern TAG = Pattern.compile("(?is)<(/?)([a-z][a-z0-9]*)\\b([^>]*)>");
    private static final Pattern ATTRIBUTE = Pattern.compile(
            "([a-zA-Z][a-zA-Z0-9-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern REMOVED = Pattern.compile(
            "(?is)<(script|style|iframe|object|svg|math|template)\\b[^>]*>.*?</\\1\\s*>");

    private ResumeRichTextUtils() {
    }

    public static String sanitize(Object value) {
        if (value == null) return "";
        String source = REMOVED.matcher(String.valueOf(value)).replaceAll("");
        Matcher tags = TAG.matcher(source);
        StringBuilder result = new StringBuilder();
        int position = 0;
        while (tags.find()) {
            result.append(escape(source.substring(position, tags.start())));
            position = tags.end();
            String tag = tags.group(2).toLowerCase(Locale.ROOT);
            if (!TAGS.contains(tag)) continue;
            if (!tags.group(1).isEmpty()) {
                if (!"br".equals(tag)) result.append("</").append(tag).append(">");
                continue;
            }
            result.append("<").append(tag);
            Matcher attributes = ATTRIBUTE.matcher(tags.group(3));
            String style = "";
            String href = "";
            while (attributes.find()) {
                String name = attributes.group(1).toLowerCase(Locale.ROOT);
                String attributeValue = attributes.group(2) != null ? attributes.group(2)
                        : attributes.group(3) != null ? attributes.group(3) : attributes.group(4);
                if ("style".equals(name)) style = safeStyle(attributeValue);
                if ("href".equals(name) && "a".equals(tag)
                        && attributeValue.trim().matches("(?is)^(https?://|mailto:|tel:).*")) {
                    href = attributeValue.trim();
                }
            }
            if (!style.isEmpty()) result.append(" style=\"").append(style).append("\"");
            if (!href.isEmpty()) result.append(" href=\"").append(escape(href))
                    .append("\" target=\"_blank\" rel=\"noopener noreferrer\"");
            result.append(">");
        }
        result.append(escape(source.substring(position)));
        return result.toString();
    }

    public static boolean hasContent(String sanitizedHtml) {
        return !sanitizedHtml.replaceAll("<[^>]*>", "")
                .replaceAll("(?i)&(?:nbsp|#0*(?:9|10|13|32|160|820[3-5]|65279)|#x0*(?:9|a|d|20|a0|200[b-d]|feff));", "")
                .replaceAll("[\\s\\u00a0\\u200B-\\u200D\\uFEFF]", "").isEmpty();
    }

    private static String safeStyle(String source) {
        StringBuilder result = new StringBuilder();
        for (String rule : source.split(";")) {
            String[] pair = rule.split(":", 2);
            if (pair.length != 2) continue;
            String property = pair[0].trim().toLowerCase(Locale.ROOT);
            String value = pair[1].trim().toLowerCase(Locale.ROOT);
            boolean allowed = switch (property) {
                case "text-align" -> value.matches("left|center|right|justify");
                case "margin-left", "margin-right" -> value.matches("0|(?:[1-9]\\d?|[12]\\d{2}|3[01]\\d|320)px");
                case "font-weight" -> value.matches("bold|700");
                case "font-style" -> "italic".equals(value);
                case "text-decoration", "text-decoration-line" -> "underline".equals(value);
                default -> false;
            };
            if (allowed) result.append(property).append(":").append(value).append(";");
        }
        return result.toString();
    }

    private static String escape(String text) {
        return text.replaceAll("&(?!(?:amp|lt|gt|quot|apos|nbsp|#\\d{1,7}|#x[0-9a-fA-F]{1,6});)", "&amp;")
                .replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
