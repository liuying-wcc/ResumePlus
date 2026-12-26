package com.wcc.pojo.dto;

public record AiReference(String source, String id) {
    public boolean valid() {
        return ("RESUME".equals(source) || "SUGGESTION".equals(source))
                && id != null && id.matches("[1-9][0-9]{0,18}");
    }
}
