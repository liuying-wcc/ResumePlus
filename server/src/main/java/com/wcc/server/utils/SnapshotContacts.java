package com.wcc.server.utils;

import java.util.*;
import java.util.regex.Pattern;

/** 对响应做深拷贝和净化，绝不改写投递时的原始快照。 */
public final class SnapshotContacts {
    public static final String HIDDEN = "[联系方式已隐藏]";
    private static final Set<String> PHONE_KEYS = Set.of("phone", "mobile", "telephone", "tel", "contactphone", "phonenumber");
    private static final Set<String> ADDRESS_KEYS = Set.of("address", "detailaddress", "streetaddress", "residence");
    private static final Pattern MOBILE = Pattern.compile("(?<![0-9])(?:\\+?86[ -]?)?1[3-9](?:[ -]?\\d){9}(?![0-9])");
    private final boolean hidePhone;
    private final Integer addressVisibility;
    private final Map<String, String> replacements = new LinkedHashMap<>();

    private SnapshotContacts(Map<String, Object> source, boolean hidePhone, Integer addressVisibility) {
        this.hidePhone = hidePhone;
        this.addressVisibility = addressVisibility;
        collect(source);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> sanitize(Map<String, Object> source, boolean hidePhone, Integer addressVisibility) {
        return (Map<String, Object>) new SnapshotContacts(source, hidePhone, addressVisibility).copy(source);
    }

    private static String key(Object key) { return String.valueOf(key).replace("_", "").toLowerCase(Locale.ROOT); }

    private void collect(Object value) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((k, v) -> {
                if (v instanceof String text && !text.isBlank()) {
                    if (hidePhone && PHONE_KEYS.contains(key(k))) replacements.put(text, HIDDEN);
                    if (addressVisibility != null && addressVisibility < 2 && ADDRESS_KEYS.contains(key(k)))
                        replacements.put(text, "[地址已隐藏]");
                }
                collect(v);
            });
        } else if (value instanceof List<?> list) list.forEach(this::collect);
    }

    private Object copy(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((k, v) -> {
                String name = String.valueOf(k);
                if (hidePhone && PHONE_KEYS.contains(key(k))) result.put(name, v == null ? null : HIDDEN);
                else if (addressVisibility != null && addressVisibility < 2 && ADDRESS_KEYS.contains(key(k))) {
                    // 不猜测自由文本中的行政区；没有独立城市字段时返回隐藏提示。
                    Object city = map.get("city");
                    result.put(name, addressVisibility == 1 && city instanceof String ? text((String) city) : "[地址已隐藏]");
                } else result.put(name, copy(v));
            });
            return result;
        }
        if (value instanceof List<?> list) return list.stream().map(this::copy).toList();
        if (value instanceof String text) return text(text);
        return value;
    }

    private String text(String value) {
        String result = value;
        // 先处理长值，避免短号码截断长号码后留下尾段。
        List<String> secrets = new ArrayList<>(replacements.keySet());
        secrets.sort(Comparator.comparingInt(String::length).reversed());
        for (String secret : secrets) {
            String replacement = replacements.get(secret);
            result = result.replace(secret, replacement);
            if (hidePhone && HIDDEN.equals(replacement)) {
                String digits = secret.replaceAll("\\D", "");
                if (!digits.isEmpty()) {
                    StringJoiner pattern = new StringJoiner("(?:[\\s()+.\\-]|%20|%2[BbDd]|&#32;)*");
                    for (char digit : digits.toCharArray()) pattern.add("(?:" + digit + "|%3" + digit + "|&#" + (int) digit + ";|&#x3" + digit + ";)");
                    result = result.replaceAll("(?i)" + pattern, java.util.regex.Matcher.quoteReplacement(HIDDEN));
                }
            }
        }
        if (hidePhone) {
            result = result.replaceAll("(?i)(?:tel|callto|sms)(?:\\s*:|%3a)[^\\s\"'<>]*", "#");
            result = MOBILE.matcher(result).replaceAll(java.util.regex.Matcher.quoteReplacement(HIDDEN));
        }
        return result;
    }
}
