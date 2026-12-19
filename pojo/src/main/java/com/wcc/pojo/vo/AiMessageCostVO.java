package com.wcc.pojo.vo;

public record AiMessageCostVO(
        String estimatedCost, String actualCost, String currency,
        String status, java.util.Map<String, Object> pricingSnapshot) {}
