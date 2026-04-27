package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Diagnosis;
import com.wcc.server.mapper.DiagnosisMapper;
import com.wcc.server.repository.DiagnosisRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DiagnosisRepositoryImpl extends ServiceImpl<DiagnosisMapper,Diagnosis> implements DiagnosisRepository {
}
