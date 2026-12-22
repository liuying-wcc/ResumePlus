package com.wcc.server.service;
import com.wcc.pojo.vo.ContentVO;
import java.util.*;
public interface ResumeContentService {
    ContentVO createModule(Long resumeId, Long userId, Integer code, Map<String,Object> data);
    void updateModule(Long resumeId, Long userId, Long contentId, Map<String,Object> data);
    void deleteModule(Long resumeId, Long userId, Long contentId);
    void reorder(Long resumeId, Long userId, List<Long> ids);
    void initialize(Long resumeId, Long userId);
}
