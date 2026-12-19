package com.wcc.server.service.impl;

import com.wcc.server.service.ResumePrivacyService;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.ResumePrivacyDTO;
import com.wcc.pojo.entity.*;
import com.wcc.pojo.enums.*;
import com.wcc.pojo.vo.ResumePrivacyVO;
import com.wcc.server.repository.*;
import com.wcc.server.utils.SnapshotContacts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ResumePrivacyServiceImpl implements ResumePrivacyService {
    private final com.wcc.server.service.ResumeReadService readGuard;
    private final ResumeRepository resumes;
    private final ResumePrivacyRepository privacy;
    private final RecruiterRepository recruiters;
    private final CompanyRepository companies;

    private Resume owned(Long id, Long userId) {
        Resume resume = resumes.getById(id);
        if (resume == null || resume.getIsDeleted() != 0 || !Objects.equals(resume.getUserId(), userId))
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        return resume;
    }

    private ResumePrivacy find(Long id) {
        return privacy.lambdaQuery().eq(ResumePrivacy::getResumeId, id).eq(ResumePrivacy::getIsDeleted, 0)
                .orderByDesc(ResumePrivacy::getUpdateTime).orderByDesc(ResumePrivacy::getId).last("LIMIT 1").one();
    }

    @Override
    public ResumePrivacyVO get(Long resumeId, Long userId) {
        owned(resumeId, userId);
        ResumePrivacy settings = find(resumeId);
        return settings == null ? new ResumePrivacyVO(2, 2) : new ResumePrivacyVO(
                settings.getPhoneVisible() == null ? 0 : settings.getPhoneVisible().getCode(),
                settings.getAddressVisible() == null ? 0 : settings.getAddressVisible().getCode());
    }

    @Override
    @Transactional
    public void update(Long resumeId, Long userId, ResumePrivacyDTO dto) {
        readGuard.writable(resumeId,userId);
        // 锁定归属简历，串行化首次写入，避免没有唯一索引时重复创建设置。
        Resume resume = resumes.lambdaQuery().eq(Resume::getId, resumeId).eq(Resume::getUserId, userId)
                .eq(Resume::getIsDeleted, 0).last("FOR UPDATE").one();
        if (resume == null) throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        if (dto == null || dto.getPhoneVisible() == null || dto.getAddressVisible() == null
                || dto.getPhoneVisible() < 0 || dto.getPhoneVisible() > 2
                || dto.getAddressVisible() < 0 || dto.getAddressVisible() > 2)
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "手机号和地址可见性均须为 0、1 或 2");
        ResumePrivacy settings = find(resumeId);
        boolean create = settings == null;
        LocalDateTime now = LocalDateTime.now();
        if (create) settings = ResumePrivacy.builder().resumeId(resumeId).createTime(now).createUser(userId).isDeleted((byte) 0).build();
        settings.setPhoneVisible(PhoneVisibleEnum.values()[dto.getPhoneVisible()]);
        settings.setAddressVisible(AddressVisibleEnum.values()[dto.getAddressVisible()]);
        settings.setUpdateTime(now);
        settings.setUpdateUser(userId);
        if (create) privacy.save(settings); else privacy.updateById(settings);
        resumes.lambdaUpdate().eq(Resume::getId, resumeId).set(Resume::getPrivacySettingId, settings.getId()).update();
    }

    @Override
    public Map<String, Object> recruiterSnapshot(Long resumeId, Long recruiterUserId, Map<String, Object> modules) {
        ResumePrivacy settings = find(resumeId);
        PhoneVisibleEnum visibility = settings == null ? PhoneVisibleEnum.EVERYONE : settings.getPhoneVisible();
        boolean phoneAllowed = visibility == PhoneVisibleEnum.EVERYONE;
        if (visibility == PhoneVisibleEnum.CERTIFIED_ENTERPRISE) {
            Recruiter recruiter = recruiters.lambdaQuery().eq(Recruiter::getUserId, recruiterUserId)
                    .eq(Recruiter::getIsDeleted, 0).one();
            Company company = recruiter == null || recruiter.getCompanyId() == null ? null : companies.getById(recruiter.getCompanyId());
            phoneAllowed = company != null && company.getIsDeleted() == 0
                    && company.getAuthStatus() == CompanyAuthStatusEnum.APPROVED.getCode();
        }
        Integer address = settings == null ? 2 : settings.getAddressVisible() == null ? 0 : settings.getAddressVisible().getCode();
        return SnapshotContacts.sanitize(modules, !phoneAllowed, address);
    }
}
