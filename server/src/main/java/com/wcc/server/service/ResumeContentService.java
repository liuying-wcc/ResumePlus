package com.wcc.server.service;

import java.util.Map;

public interface ResumeContentService {

    /**
     * 更新指定模块内容（upsert：存在则覆盖，不存在则新建）
     * <p>
     * 同时刷新简历的 lastCompileTime。
     */
    void updateModule(Long resumeId, Long userId, Integer moduleType, Map<String, Object> moduleData);
}
