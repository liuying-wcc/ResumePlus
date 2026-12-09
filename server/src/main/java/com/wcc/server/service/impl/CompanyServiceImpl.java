package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.vo.CompanyVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;

    @Override
    public PageResult<CompanyVO> listCompanies(Integer authStatus, String keyword, String industry, String companyScale, int page, int size) {
        IPage<Company> companyPage = companyRepository.lambdaQuery()
                .eq(authStatus != null, Company::getAuthStatus,
                        authStatus == null ? null : authStatus.byteValue())
                .like(StringUtils.hasText(keyword), Company::getCompanyName, keyword)
                .eq(StringUtils.hasText(industry), Company::getIndustry, industry)
                .eq(StringUtils.hasText(companyScale), Company::getCompanyScale, companyScale)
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
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "审核结果不能为空");
        }
        if (authStatus != 2 && authStatus != 3) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的审核状态");
        }
        if (authStatus == 3 && (rejectReason == null || rejectReason.isBlank())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "驳回时必须填写原因");
        }

        Company company = companyRepository.getById(id);
        if (company == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "企业不存在");
        }
        if (company.getAuthStatus() != (byte) 1) {
            throw new BaseException(ErrorCode.CONFLICT, "该企业不在审核中，无法审核");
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
