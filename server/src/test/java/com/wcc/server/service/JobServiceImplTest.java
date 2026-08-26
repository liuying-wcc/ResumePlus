package com.wcc.server.service;

import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.JobCreateDTO;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Job;
import com.wcc.pojo.entity.Recruiter;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.JobRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.service.PayOrderService;
import com.wcc.server.service.impl.JobServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobServiceImplTest {

    @Mock
    JobRepository jobRepository;
    @Mock
    RecruiterRepository recruiterRepository;
    @Mock
    CompanyRepository companyRepository;
    @Mock
    PayOrderService payOrderService;
    @InjectMocks
    JobServiceImpl jobService;

    @Mock
    LambdaQueryChainWrapper<Recruiter> recruiterChain;
    @Mock
    LambdaQueryChainWrapper<Job> jobChain;

    @BeforeEach
    void setUp() {
        when(recruiterRepository.lambdaQuery()).thenReturn(recruiterChain);
        when(recruiterChain.eq(any(SFunction.class), any())).thenReturn(recruiterChain);
        // 职位数量上限：job 计数链 + 免费用户权益
        when(jobRepository.lambdaQuery()).thenReturn(jobChain);
        when(jobChain.eq(any(SFunction.class), any())).thenReturn(jobChain);
        when(payOrderService.getMyPrivilege(any())).thenReturn(PrivilegeVO.builder().isVip(false).build());
    }

    @Test
    void createJob_recruiterMissing_throws() {
        when(recruiterChain.one()).thenReturn(null);
        JobCreateDTO dto = JobCreateDTO.builder().title("Java开发").jobType(2).build();
        assertThrows(BaseException.class, () -> jobService.createJob(1L, dto));
    }

    @Test
    void createJob_companyNotCertified_throws() {
        Recruiter recruiter = Recruiter.builder().id(1L).userId(1L).companyId(2L).build();
        when(recruiterChain.one()).thenReturn(recruiter);
        // authStatus = 0（未认证）
        when(companyRepository.getById(2L)).thenReturn(Company.builder().id(2L).authStatus((byte) 0).build());

        JobCreateDTO dto = JobCreateDTO.builder().title("Java开发").jobType(2).build();
        assertThrows(BaseException.class, () -> jobService.createJob(1L, dto));
    }

    @Test
    void createJob_success_setsRecruitingStatus() {
        Recruiter recruiter = Recruiter.builder().id(1L).userId(1L).companyId(2L).build();
        when(recruiterChain.one()).thenReturn(recruiter);
        // authStatus = 2（已认证）
        when(companyRepository.getById(2L)).thenReturn(Company.builder().id(2L).authStatus((byte) 2).build());

        JobCreateDTO dto = JobCreateDTO.builder()
                .title("Java开发").jobType(2).salaryRange("15k-25k").city("北京").build();
        jobService.createJob(1L, dto);

        ArgumentCaptor<Job> captor = ArgumentCaptor.forClass(Job.class);
        verify(jobRepository).save(captor.capture());
        Job saved = captor.getValue();
        assertEquals("Java开发", saved.getTitle());
        assertEquals(RecruitmentStatusEnum.RECRUITING, saved.getStatus());
        assertEquals(1L, saved.getRecruiterId());
        assertEquals(2L, saved.getCompanyId());
    }

    @Test
    void updateJobStatus_notOwned_throws() {
        Recruiter recruiter = Recruiter.builder().id(1L).userId(1L).companyId(2L).build();
        when(recruiterChain.one()).thenReturn(recruiter);
        // 职位属于其他招聘者
        when(jobRepository.getById(10L)).thenReturn(Job.builder().id(10L).recruiterId(99L).build());

        assertThrows(BaseException.class, () -> jobService.updateJobStatus(10L, 1L, 0));
    }

    @Test
    void updateJobStatus_invalidStatus_throws() {
        Recruiter recruiter = Recruiter.builder().id(1L).userId(1L).companyId(2L).build();
        when(recruiterChain.one()).thenReturn(recruiter);
        when(jobRepository.getById(10L)).thenReturn(Job.builder().id(10L).recruiterId(1L).build());

        assertThrows(BaseException.class, () -> jobService.updateJobStatus(10L, 1L, 99));
    }
}
