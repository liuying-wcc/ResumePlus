package com.wcc.server.service;

import com.wcc.pojo.dto.CompanyDTO;
import com.wcc.pojo.vo.CompanyVO;

public interface RecruiterService {

    /**
     * 我的企业信息（未创建返回 null）
     */
    CompanyVO getMyCompany(Long userId);

    /**
     * 保存草稿：upsert 企业信息，不改变认证状态（草稿保持 0，驳回保持 3）
     */
    void saveCompanyDraft(Long userId, CompanyDTO dto);

    /**
     * 提交认证：校验必填后置状态为 1（认证中）
     */
    void submitCompany(Long userId, CompanyDTO dto);
}
