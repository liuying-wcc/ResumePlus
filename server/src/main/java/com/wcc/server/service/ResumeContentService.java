package com.wcc.server.service;

import com.wcc.pojo.vo.ContentCreateVO;
import com.wcc.pojo.vo.VersionVO;

import java.util.List;
import java.util.Map;

public interface ResumeContentService {
    ContentCreateVO createModule(Long resumeId, Long userId, Integer code, Map<String, Object> data, Long expectedResumeVersion);

    VersionVO updateModule(Long resumeId, Long userId, Long contentId, Map<String, Object> data, Long expectedContentVersion);

    VersionVO deleteModule(Long resumeId, Long userId, Long contentId, Long expectedResumeVersion);

    VersionVO reorder(Long resumeId, Long userId, List<Long> ids, Long expectedResumeVersion);

    void initialize(Long resumeId, Long userId);
}
