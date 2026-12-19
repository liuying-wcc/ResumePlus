package com.wcc.pojo.vo;

public record AiModelVO(
        String modelCode,
        String modelName,
        long contextLimit,
        long initialTokens,
        boolean defaultModel) {}
