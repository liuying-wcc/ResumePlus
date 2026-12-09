package com.wcc.server.service;

import com.wcc.pojo.dto.ResumePrivacyDTO;
import com.wcc.pojo.vo.ResumePrivacyVO;
import java.util.Map;

public interface ResumePrivacyService {
    ResumePrivacyVO get(Long resumeId, Long userId);
    void update(Long resumeId, Long userId, ResumePrivacyDTO dto);
    Map<String, Object> recruiterSnapshot(Long resumeId, Long recruiterUserId, boolean canViewPhone, Map<String, Object> modules);
}
