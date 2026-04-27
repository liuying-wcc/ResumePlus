package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Resume;
import com.wcc.server.mapper.ResumeMapper;
import com.wcc.server.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResumeRepositoryImpl extends ServiceImpl<ResumeMapper,Resume> implements ResumeRepository {
}
