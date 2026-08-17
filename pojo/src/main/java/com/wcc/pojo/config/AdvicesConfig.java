package com.wcc.pojo.config;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 简历诊断建议（对应 diagnosis.advices）
 */
@Data
public class AdvicesConfig implements Serializable {

    /** 建议列表 */
    private List<Advice> advices = new ArrayList<>();

    @Data
    public static class Advice implements Serializable {
        /** 模块标识（basic / work / edu / project / skill） */
        private String module;
        /** 模块名称 */
        private String moduleName;
        /** 严重级别（info / warning / error） */
        private String level;
        /** 问题描述 */
        private String problem;
        /** 改进建议 */
        private String suggestion;
    }
}
