package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.ResumeShare;
import com.wcc.server.mapper.ResumeShareMapper;
import com.wcc.server.repository.ResumeShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResumeShareRepositoryImpl extends ServiceImpl<ResumeShareMapper, ResumeShare> implements ResumeShareRepository {
}
