package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.server.mapper.ResumeContentMapper;
import com.wcc.server.repository.ResumeContentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResumeContentRepositoryImpl extends ServiceImpl<ResumeContentMapper,ResumeContent> implements ResumeContentRepository {
}
