package com.wcc.pojo.vo;

/**
 * 新增自定义模块返回体（模块详情 + 递增后的 resume.version）。
 */
public record ContentCreateVO(
        ContentVO content,
        Long resumeVersion) {}
