package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.CompanyDTO;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Recruiter;
import com.wcc.pojo.vo.CompanyVO;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.service.RecruiterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class RecruiterServiceImpl implements RecruiterService {

    private final RecruiterRepository recruiterRepository;
    private final CompanyRepository companyRepository;

    @Override
    public CompanyVO getMyCompany(Long userId) {
        Recruiter recruiter = findRecruiter(userId);
        if (recruiter == null || recruiter.getCompanyId() == null) {
            return null;
        }
        Company company = companyRepository.getById(recruiter.getCompanyId());
        if (company == null) {
            return null;
        }
        return toVO(company, recruiter);
    }

    @Override
    @Transactional
    public void saveCompanyDraft(Long userId, CompanyDTO dto) {
        Recruiter recruiter = getOrCreateRecruiter(userId, dto);
        Company company = getOrCreateCompany(recruiter, dto);
        // 保存草稿不改变认证状态（草稿保持 0，驳回保持 3）
        companyRepository.updateById(company);
        recruiterRepository.updateById(recruiter);
    }

    @Override
    @Transactional
    public void submitCompany(Long userId, CompanyDTO dto) {
        // 提交认证必填校验
        if (dto.getCompanyName() == null || dto.getCompanyName().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "企业名称不能为空");
        }
        if (dto.getIndustry() == null || dto.getIndustry().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "所属行业不能为空");
        }
        if (dto.getLicenseImg() == null || dto.getLicenseImg().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请上传营业执照");
        }

        Recruiter recruiter = getOrCreateRecruiter(userId, dto);
        Company company = getOrCreateCompany(recruiter, dto);
        company.setAuthStatus((byte) 1); // 认证中
        companyRepository.updateById(company);
        recruiterRepository.updateById(recruiter);
    }

    // ==================== 内部方法 ====================

    private Recruiter findRecruiter(Long userId) {
        return recruiterRepository.lambdaQuery()
                .eq(Recruiter::getUserId, userId)
                .one();
    }

    /**
     * 懒建 recruiter 行（注册时不创建，首次维护企业信息时补建），并同步 position/contactPhone
     */
    private Recruiter getOrCreateRecruiter(Long userId, CompanyDTO dto) {
        Recruiter recruiter = findRecruiter(userId);
        if (recruiter == null) {
            recruiter = Recruiter.builder()
                    .userId(userId)
                    .position(dto.getPosition())
                    .contactPhone(dto.getContactPhone())
                    .isAdmin((byte) 1)
                    .isDeleted((byte) 0)
                    .build();
            recruiterRepository.save(recruiter);
        } else {
            recruiter.setPosition(dto.getPosition());
            recruiter.setContactPhone(dto.getContactPhone());
        }
        return recruiter;
    }

    /**
     * 取或建企业（新建时校验名称唯一，回填 recruiter.companyId）
     */
    private Company getOrCreateCompany(Recruiter recruiter, CompanyDTO dto) {
        Company company = recruiter.getCompanyId() == null
                ? null : companyRepository.getById(recruiter.getCompanyId());

        if (company == null) {
            checkNameUnique(dto.getCompanyName(), null);
            LocalDateTime now = LocalDateTime.now();
            company = Company.builder()
                    .companyName(dto.getCompanyName())
                    .logo(dto.getLogo())
                    .licenseImg(dto.getLicenseImg())
                    .industry(dto.getIndustry())
                    .companyScale(dto.getCompanyScale())
                    .companyType(dto.getCompanyType())
                    .intro(dto.getIntro())
                    .authStatus((byte) 0)
                    .createTime(now)
                    .updateTime(now)
                    .createUser(recruiter.getUserId())
                    .updateUser(recruiter.getUserId())
                    .isDeleted((byte) 0)
                    .build();
            companyRepository.save(company);
            recruiter.setCompanyId(company.getId());
        } else {
            checkNameUnique(dto.getCompanyName(), company.getId());
            company.setCompanyName(dto.getCompanyName());
            company.setLogo(dto.getLogo());
            company.setLicenseImg(dto.getLicenseImg());
            company.setIndustry(dto.getIndustry());
            company.setCompanyScale(dto.getCompanyScale());
            company.setCompanyType(dto.getCompanyType());
            company.setIntro(dto.getIntro());
            company.setUpdateTime(LocalDateTime.now());
            company.setUpdateUser(recruiter.getUserId());
        }
        return company;
    }

    private void checkNameUnique(String companyName, Long excludeId) {
        if (companyName == null || companyName.isBlank()) {
            return;
        }
        Long count = companyRepository.lambdaQuery()
                .eq(Company::getCompanyName, companyName)
                .ne(excludeId != null, Company::getId, excludeId)
                .count();
        if (count != null && count > 0) {
            throw new BaseException(ErrorCode.DUPLICATE_NAME, "企业名称已存在");
        }
    }

    private CompanyVO toVO(Company company, Recruiter recruiter) {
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
                .position(recruiter.getPosition())
                .contactPhone(recruiter.getContactPhone())
                .createTime(company.getCreateTime())
                .updateTime(company.getUpdateTime())
                .build();
    }
}
