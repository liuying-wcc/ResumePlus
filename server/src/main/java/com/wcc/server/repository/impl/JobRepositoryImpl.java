package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Job;
import com.wcc.server.mapper.JobMapper;
import com.wcc.server.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JobRepositoryImpl extends ServiceImpl<JobMapper,Job> implements JobRepository {
}
