package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.config.ResumeStyleConfig;
import com.wcc.pojo.dto.ShareDTO;
import com.wcc.pojo.dto.ShareQueryDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.ResumeShare;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.vo.ShareDataVO;
import com.wcc.pojo.vo.ShareVO;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.ResumeShareRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.ResumeShareService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ResumeShareServiceImpl implements ResumeShareService {

    private final com.wcc.server.service.ResumeContentService contentService;
    private final ResumeShareRepository resumeShareRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final PasswordEncoder passwordEncoder;

    private static final long DEFAULT_EXPIRE_DAYS = 7;

    @Override
    public ShareVO createShare(Long userId, Long resumeId, ShareDTO dto) {
        // 校验简历归属
        Resume resume = resumeRepository.getById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }

        long expireDays = dto.getExpireDays() == null || dto.getExpireDays() <= 0
                ? DEFAULT_EXPIRE_DAYS : dto.getExpireDays();
        String encodedPassword = dto.getPassword() == null || dto.getPassword().isBlank()
                ? null : passwordEncoder.encode(dto.getPassword());

        // 一个简历保留一条有效分享：存在则复用，只更新密码/有效期
        ResumeShare existing = resumeShareRepository.lambdaQuery()
                .eq(ResumeShare::getResumeId, resumeId)
                .one();
        if (existing != null) {
            existing.setPassword(encodedPassword);
            existing.setExpireTime(LocalDateTime.now().plusDays(expireDays));
            resumeShareRepository.updateById(existing);
            return toVO(existing);
        }

        String code = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        ResumeShare share = ResumeShare.builder()
                .shareCode(code)
                .resumeId(resumeId)
                .isPublic((byte) 1)
                .password(encodedPassword)
                .viewCount(0)
                .expireTime(LocalDateTime.now().plusDays(expireDays))
                .createTime(LocalDateTime.now())
                .version(0)
                .isDeleted((byte) 0)
                .build();
        resumeShareRepository.save(share);

        log.info("生成分享链接: resumeId={}, code={}", resumeId, code);
        return toVO(share);
    }

    @Override
    public ShareDataVO queryShare(ShareQueryDTO dto) {
        if (dto.getCode() == null || dto.getCode().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "分享码不能为空");
        }

        ResumeShare share = resumeShareRepository.lambdaQuery()
                .eq(ResumeShare::getShareCode, dto.getCode())
                .one();
        if (share == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "分享链接不存在或已失效");
        }
        if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new BaseException(ErrorCode.SHARE_EXPIRED, "分享链接已过期");
        }

        // 密码校验
        if (share.getPassword() != null && !share.getPassword().isEmpty()) {
            if (dto.getPassword() == null || dto.getPassword().isBlank()) {
                throw new BaseException(ErrorCode.SHARE_PASSWORD, "该简历设置了访问密码");
            }
            if (!passwordEncoder.matches(dto.getPassword(), share.getPassword())) {
                throw new BaseException(ErrorCode.SHARE_PASSWORD, "访问密码错误");
            }
        }

        // 访问计数 + 1
        share.setViewCount(share.getViewCount() + 1);
        resumeShareRepository.updateById(share);

        // 组装渲染数据
        Resume resume = resumeRepository.getById(share.getResumeId());
        if (resume == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }

        contentService.initialize(resume.getId(),resume.getUserId());

        List<ResumeContent> contents = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, share.getResumeId()).eq(ResumeContent::getIsDeleted, 0)
                .orderByAsc(ResumeContent::getSortOrder)
                .list();
        Map<String, Object> modules = com.wcc.server.utils.ModuleDocuments.pack(contents, resume.getLanguage());

        ResumeStyleConfig templateConfig = null;
        if (resume.getTemplateId() != null) {
            Template template = templateRepository.getById(resume.getTemplateId());
            if (template != null) {
                templateConfig = template.getConfigJson();
            }
        }

        return ShareDataVO.builder()
                .title(resume.getTitle())
                .modules(modules)
                .templateConfig(templateConfig)
                .build();
    }

    private ShareVO toVO(ResumeShare share) {
        return ShareVO.builder()
                .shareCode(share.getShareCode())
                .url("/share/" + share.getShareCode())
                .expireTime(share.getExpireTime())
                .build();
    }
}
