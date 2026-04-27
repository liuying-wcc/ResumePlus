package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Recruiter;
import com.wcc.server.mapper.RecruiterMapper;
import com.wcc.server.repository.RecruiterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class RecruiterRepositoryImpl extends ServiceImpl<RecruiterMapper, Recruiter> implements RecruiterRepository {
}
