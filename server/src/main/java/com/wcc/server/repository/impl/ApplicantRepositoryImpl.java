package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Applicant;
import com.wcc.server.mapper.ApplicantMapper;
import com.wcc.server.repository.ApplicantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplicantRepositoryImpl extends ServiceImpl<ApplicantMapper, Applicant> implements ApplicantRepository {
}
