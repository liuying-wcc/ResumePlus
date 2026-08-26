package com.wcc.server.service;

import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.service.impl.ResumeContentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResumeContentServiceImplTest {

    @Mock
    ResumeRepository resumeRepository;
    @Mock
    ResumeContentRepository resumeContentRepository;
    @InjectMocks
    ResumeContentServiceImpl resumeContentService;

    @Mock
    LambdaQueryChainWrapper<ResumeContent> contentChain;

    @BeforeEach
    void setUp() {
        when(resumeContentRepository.lambdaQuery()).thenReturn(contentChain);
        when(contentChain.eq(any(SFunction.class), any())).thenReturn(contentChain);
        when(contentChain.orderByDesc(any(SFunction.class))).thenReturn(contentChain);
        when(contentChain.last(anyString())).thenReturn(contentChain);
    }

    @Test
    void updateModule_resumeNotOwned_throws() {
        when(resumeRepository.getById(1L)).thenReturn(null);
        assertThrows(BaseException.class,
                () -> resumeContentService.updateModule(1L, 99L, 2, Map.of()));
    }

    @Test
    void updateModule_invalidModuleType_throws() {
        when(resumeRepository.getById(1L)).thenReturn(Resume.builder().id(1L).userId(1L).build());
        assertThrows(BaseException.class,
                () -> resumeContentService.updateModule(1L, 1L, 99, Map.of()));
    }

    @Test
    void updateModule_existingModule_updatesAndRefreshesResume() {
        when(resumeRepository.getById(1L)).thenReturn(Resume.builder().id(1L).userId(1L).build());
        ResumeContent existing = ResumeContent.builder()
                .id(5L).resumeId(1L).moduleType(ModuleTypeEnum.WORK).build();
        when(contentChain.one()).thenReturn(existing);

        Map<String, Object> data = Map.of("items", List.of());
        resumeContentService.updateModule(1L, 1L, 2, data);

        // 更新模块内容
        verify(resumeContentRepository).updateById(existing);
        // 刷新简历编辑时间
        verify(resumeRepository).updateById(any(Resume.class));
    }

    @Test
    void updateModule_missingModule_insertsNew() {
        when(resumeRepository.getById(1L)).thenReturn(Resume.builder().id(1L).userId(1L).build());
        // 不存在该模块 → 查最大排序返回 null
        when(contentChain.one()).thenReturn(null);

        resumeContentService.updateModule(1L, 1L, 3, Map.of());

        org.mockito.ArgumentCaptor<ResumeContent> captor =
                org.mockito.ArgumentCaptor.forClass(ResumeContent.class);
        verify(resumeContentRepository).save(captor.capture());
        assertEquals(ModuleTypeEnum.EDU, captor.getValue().getModuleType());
        assertEquals(1, captor.getValue().getSortOrder());
        // 简历时间也要刷新
        verify(resumeRepository).updateById(any(Resume.class));
    }
}
