package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 润色结果 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PolishVO {

    /** 润色后的文本（规则改写：弱描述补强动词） */
    private String polished;

    /** 改进建议列表 */
    private List<String> suggestions;
}
