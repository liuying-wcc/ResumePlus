package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 润色请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PolishDTO {

    /** 需要润色的文本（如某条工作描述） */
    private String text;
}
