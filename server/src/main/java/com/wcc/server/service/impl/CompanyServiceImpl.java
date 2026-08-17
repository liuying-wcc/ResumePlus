package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.vo.CompanyVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;

    @Override
    public PageResult<CompanyVO> listCompanies(Integer authStatus, int page, int size) {
        IPage<Company> companyPage = companyRepository.lambdaQuery()
                .eq(authStatus != null, Company::getAuthStatus,
                        authStatus == null ? null : authStatus.byteValue())
                .orderByDesc(Company::getUpdateTime)
                .page(new Page<>(page, size));

        List<CompanyVO> voList = companyPage.getRecords().stream()
                .map(this::toVO)
                .toList();
        return PageResult.of(companyPage, voList);
    }

    @Override
    public void reviewCompany(Long id, Integer authStatus, String rejectReason) {
        if (authStatus == null) {
            throw new BaseException("审核结果不能为空", 4001);
        }
        if (authStatus != 2 && authStatus != 3) {
            throw new BaseException("无效的审核状态", 4001);
        }
        if (authStatus == 3 && (rejectReason == null || rejectReason.isBlank())) {
            throw new BaseException("驳回时必须填写原因", 4001);
        }

        Company company = companyRepository.getById(id);
        if (company == null) {
            throw new BaseException("企业不存在", 404);
        }
        if (company.getAuthStatus() != (byte) 1) {
            throw new BaseException("该企业不在审核中，无法审核", 4001);
        }

        company.setAuthStatus(authStatus.byteValue());
        company.setRejectReason(authStatus == 3 ? rejectReason : null);
        company.setUpdateTime(LocalDateTime.now());
        companyRepository.updateById(company);
    }

    private CompanyVO toVO(Company company) {
        return CompanyVO.builder()
                .id(company.getId())
                .companyName(company.getCompanyName())
                .logo(company.getLogo())
                .licenseImg(company.getLicenseImg())
                .industry(company.getIndustry())
                .companyScale(company.getCompanyScale())
                .companyType(company.getCompanyType())
                .intro(company.getIntro())
                .authStatus((int) company.getAuthStatus())
                .rejectReason(company.getRejectReason())
                .createTime(company.getCreateTime())
                .updateTime(company.getUpdateTime())
                .build();
    }
}
