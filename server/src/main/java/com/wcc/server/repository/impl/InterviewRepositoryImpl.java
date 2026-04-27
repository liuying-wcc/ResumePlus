package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Interview;
import com.wcc.server.mapper.InterviewMapper;
import com.wcc.server.repository.InterviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class InterviewRepositoryImpl extends ServiceImpl<InterviewMapper,Interview> implements InterviewRepository {
}
