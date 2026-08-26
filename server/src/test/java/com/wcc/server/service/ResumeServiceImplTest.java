package com.wcc.server.service;

import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.impl.ResumeServiceImpl;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResumeServiceImplTest {

    @Mock
    ResumeRepository resumeRepository;
    @Mock
    ResumeContentRepository resumeContentRepository;
    @Mock
    TemplateRepository templateRepository;
    @InjectMocks
    ResumeServiceImpl resumeService;

    @Mock
    LambdaQueryChainWrapper<ResumeContent> contentChain;

    @BeforeEach
    void setUp() {
        when(resumeContentRepository.lambdaQuery()).thenReturn(contentChain);
        when(contentChain.eq(any(SFunction.class), any())).thenReturn(contentChain);
        when(contentChain.orderByAsc(any(SFunction.class))).thenReturn(contentChain);
        when(contentChain.orderByDesc(any(SFunction.class))).thenReturn(contentChain);
    }

    @Test
    void createResume_blankTitle_throws() {
        ResumeCreateDTO dto = ResumeCreateDTO.builder().title("  ").templateId(1L).build();
        assertThrows(BaseException.class, () -> resumeService.createResume(1L, dto));
    }

    @Test
    void createResume_templateNotFound_throws() {
        when(templateRepository.getById(1L)).thenReturn(null);
        ResumeCreateDTO dto = ResumeCreateDTO.builder().title("Java开发-张三").templateId(1L).build();
        assertThrows(BaseException.class, () -> resumeService.createResume(1L, dto));
    }

    @Test
    void createResume_success_initializesFiveModules() {
        when(templateRepository.getById(1L)).thenReturn(new Template());
        // 模拟 save 回填主键
        doAnswer(inv -> {
            ((Resume) inv.getArgument(0)).setId(100L);
            return true;
        }).when(resumeRepository).save(any(Resume.class));

        ResumeCreateDTO dto = ResumeCreateDTO.builder()
                .title("Java开发-张三").templateId(1L).targetJob("Java开发").build();
        Long id = resumeService.createResume(1L, dto);

        assertNotNull(id);
        assertEquals(100L, id);
        // 简历 + 5 个空模块
        verify(resumeRepository).save(any(Resume.class));
        verify(resumeContentRepository, times(5)).save(any(ResumeContent.class));
    }

    @Test
    void getResumeDetail_notOwned_throws() {
        Resume resume = Resume.builder().id(10L).userId(99L).build();
        when(resumeRepository.getById(10L)).thenReturn(resume);
        assertThrows(BaseException.class, () -> resumeService.getResumeDetail(10L, 1L));
    }

    @Test
    void getResumeDetail_notExist_throws() {
        when(resumeRepository.getById(10L)).thenReturn(null);
        assertThrows(BaseException.class, () -> resumeService.getResumeDetail(10L, 1L));
    }

    @Test
    void duplicateResume_notOwned_throws() {
        Resume resume = Resume.builder().id(10L).userId(99L).build();
        when(resumeRepository.getById(10L)).thenReturn(resume);
        assertThrows(BaseException.class, () -> resumeService.duplicateResume(10L, 1L));
    }

    @Test
    void duplicateResume_success_deepCopiesContent() {
        Resume source = Resume.builder()
                .id(10L).userId(1L).title("Java开发-张三").templateId(1L).build();
        when(resumeRepository.getById(10L)).thenReturn(source);
        doAnswer(inv -> {
            ((Resume) inv.getArgument(0)).setId(11L);
            return true;
        }).when(resumeRepository).save(any(Resume.class));

        when(contentChain.list()).thenReturn(List.of(
                ResumeContent.builder()
                        .moduleType(ModuleTypeEnum.BASIC)
                        .moduleData(Map.of("name", "张三"))
                        .sortOrder(1)
                        .build()));

        Long newId = resumeService.duplicateResume(10L, 1L);

        assertNotNull(newId);
        assertEquals(11L, newId);
        // 标题带「（副本）」后缀
        org.mockito.ArgumentCaptor<Resume> captor = org.mockito.ArgumentCaptor.forClass(Resume.class);
        verify(resumeRepository).save(captor.capture());
        assertTrue(captor.getValue().getTitle().contains("（副本）"));
        // 深拷贝了 1 条内容模块
        verify(resumeContentRepository, times(1)).save(any(ResumeContent.class));
    }

    @Test
    void deleteResume_notOwned_throws() {
        when(resumeRepository.getById(10L)).thenReturn(null);
        assertThrows(BaseException.class, () -> resumeService.deleteResume(10L, 1L));
    }
}
