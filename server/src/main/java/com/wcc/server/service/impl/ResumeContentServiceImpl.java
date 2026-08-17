package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.service.ResumeContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ResumeContentServiceImpl implements ResumeContentService {

    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;

    @Override
    @Transactional
    public void updateModule(Long resumeId, Long userId, Integer moduleType, Map<String, Object> moduleData) {
        // 1. 校验简历归属
        Resume resume = resumeRepository.getById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException("简历不存在", 404);
        }

        // 2. 校验模块类型
        ModuleTypeEnum typeEnum = resolveModuleType(moduleType);

        // 3. upsert 模块内容
        ResumeContent existing = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId)
                .eq(ResumeContent::getModuleType, typeEnum)
                .one();
        if (existing != null) {
            existing.setModuleData(moduleData);
            resumeContentRepository.updateById(existing);
        } else {
            ResumeContent maxSortRow = resumeContentRepository.lambdaQuery()
                    .eq(ResumeContent::getResumeId, resumeId)
                    .orderByDesc(ResumeContent::getSortOrder)
                    .last("LIMIT 1")
                    .one();
            int nextSort = (maxSortRow == null || maxSortRow.getSortOrder() == null)
                    ? 1 : maxSortRow.getSortOrder() + 1;
            resumeContentRepository.save(ResumeContent.builder()
                    .resumeId(resumeId)
                    .moduleType(typeEnum)
                    .moduleData(moduleData)
                    .sortOrder(nextSort)
                    .isDeleted((byte) 0)
                    .build());
        }

        // 4. 刷新简历编辑时间
        resume.setLastCompileTime(LocalDateTime.now());
        resume.setUpdateTime(LocalDateTime.now());
        resume.setUpdateUser(userId);
        resumeRepository.updateById(resume);
    }

    /**
     * code → 模块类型枚举，无效则抛 4001
     */
    private ModuleTypeEnum resolveModuleType(Integer moduleType) {
        if (moduleType == null) {
            throw new BaseException("模块类型不能为空", 4001);
        }
        for (ModuleTypeEnum type : ModuleTypeEnum.values()) {
            if (type.getCode().equals(moduleType)) {
                return type;
            }
        }
        throw new BaseException("无效的模块类型: " + moduleType, 4001);
    }
}
