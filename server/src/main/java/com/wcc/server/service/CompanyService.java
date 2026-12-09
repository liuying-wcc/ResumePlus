package com.wcc.server.service;

import com.wcc.pojo.vo.CompanyVO;
import com.wcc.pojo.vo.PageResult;

public interface CompanyService {

    /**
     * 企业审核列表（管理员，可按认证状态筛选）
     */
    PageResult<CompanyVO> listCompanies(Integer authStatus, String keyword, String industry, String companyScale, int page, int size);

    /**
     * 企业审核：通过（authStatus=2）或驳回（authStatus=3 + 驳回原因）
     */
    void reviewCompany(Long id, Integer authStatus, String rejectReason);
}
