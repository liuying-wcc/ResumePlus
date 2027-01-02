package com.wcc.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 采纳单条 AI 修改建议后的增量同步响应体（覆盖 ADD / UPDATE / DELETE / REORDER）。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SuggestionApplyVO(
        String operation,
        Long resumeVersion,
        Long contentId,
        Long contentVersion,
        ContentVO content,
        List<Long> order) {}
