package com.wcc.pojo.vo;

public record AiContextUsageVO(String model, long tokens, long limit, boolean estimated, boolean allowed) {}
