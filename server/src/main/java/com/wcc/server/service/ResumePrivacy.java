package com.wcc.server.service;

import com.wcc.pojo.enums.ModuleTypeEnum;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 边界隐私脱敏与还原器：
 * 1) 自由文本/富文本中的邮箱、手机号/证件号、data:image/ 与零散链接一律脱敏为 [已隐藏]；
 * 2) 严格豁免 3 个结构化公开链接字段（PROJECT.link / OPENSOURCE.projectUrl / OPENSOURCE.contributionUrl），
 *    仅放行合法 http/https 且不含内嵌凭据的 URL。
 */
final class ResumePrivacy {
    private static final String MASK = "[已隐藏]";
    private static final int MAX_PUBLIC_URL_LENGTH = 1024;
    private static final Pattern PRIVATE = Pattern.compile(
            "(?i)https?://[^\\s<>]+|data:image/[^\\s<>]+|[\\w.+-]+@[\\w.-]+|(?<!\\d)\\d[\\d -]{9,17}[\\dxX](?!\\d)");
    private static final Pattern TAG = Pattern.compile("(?i)<(/?)([a-z][a-z0-9]*)\\b[^<>]*>");
    private static final Set<String> ALLOWED = Set.of(
            "p", "br", "div", "b", "strong", "em", "i", "s", "u",
            "ol", "ul", "li", "blockquote", "span", "h1", "h2", "h3", "h4", "h5", "h6");
    private static final Pattern SAFE = Pattern.compile(
            "</?(?:p|br|div|b|strong|em|i|s|u|ol|ul|li|blockquote|span|h[1-6])>|<br />|<ol start=\"[0-9]+\">");

    private ResumePrivacy() {
    }

    static boolean isPublicUrlField(ModuleTypeEnum kind, String field) {
        if (kind == null || field == null) {
            return false;
        }
        return (kind == ModuleTypeEnum.PROJECT && "link".equals(field))
                || (kind == ModuleTypeEnum.OPENSOURCE
                && ("projectUrl".equals(field) || "contributionUrl".equals(field)));
    }

    static boolean isValidHttpUrl(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_PUBLIC_URL_LENGTH) {
            return false;
        }
        if (raw.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme();
            return uri.getHost() != null
                    && !uri.getHost().isBlank()
                    && uri.getUserInfo() == null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** 读出结构化公开链接：合法 http/https 原样放行；异常文本仍走脱敏防线。 */
    static String readPublicUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.strip();
        return isValidHttpUrl(trimmed) ? trimmed : mask(trimmed, false, new ArrayList<>());
    }

    /** 写入结构化公开链接：允许留空或合法 http/https，不接受内嵌凭据或非法协议。 */
    static String writePublicUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.strip();
        if (!isValidHttpUrl(trimmed)) {
            throw new ResumePatch.Correction("INVALID_URL");
        }
        return trimmed;
    }

    private static String text(String raw, List<String> secrets, boolean rich) {
        String value = rich ? HtmlUtils.htmlUnescape(raw) : raw;
        var matcher = PRIVATE.matcher(value);
        String masked = matcher.replaceAll(m -> {
            secrets.add(m.group());
            return MASK;
        });
        return rich ? HtmlUtils.htmlEscape(masked, "UTF-8") : masked;
    }

    static String mask(String raw, boolean rich, List<String> secrets) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        if (!rich) {
            return text(raw, secrets, false);
        }
        var out = new StringBuilder();
        var tags = TAG.matcher(raw);
        int start = 0;
        while (tags.find()) {
            out.append(text(raw.substring(start, tags.start()), secrets, true));
            String name = tags.group(2).toLowerCase(Locale.ROOT);
            if (ALLOWED.contains(name)) {
                out.append("<").append(tags.group(1)).append(name).append(">");
            }
            start = tags.end();
        }
        return out.append(text(raw.substring(start), secrets, true)).toString();
    }

    static String restore(String old, String value, boolean rich) {
        String safeOld = old == null ? "" : old;
        String safeVal = value == null ? "" : value;
        if (rich && SAFE.matcher(safeVal).replaceAll("").contains("<")) {
            throw new ResumePatch.Correction("INVALID_MARKUP");
        }
        var secrets = new ArrayList<String>();
        mask(safeOld, rich, secrets);
        String[] parts = safeVal.split(Pattern.quote(MASK), -1);
        if (parts.length != secrets.size() + 1) {
            throw new ResumePatch.Correction("PROTECTED_VALUE");
        }
        var result = new StringBuilder(parts[0]);
        for (int i = 0; i < secrets.size(); i++) {
            var secret = secrets.get(i);
            result.append(rich ? HtmlUtils.htmlEscape(secret, "UTF-8") : secret).append(parts[i + 1]);
        }
        return result.toString();
    }

    static boolean containsMaskToken(String value) {
        return value != null && value.contains(MASK);
    }
}
