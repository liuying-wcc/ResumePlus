package com.wcc.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 正式简历 / 内容模块写操作返回的双层乐观锁版本基线。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VersionVO(
        Long resumeVersion,
        Long contentVersion) {}
