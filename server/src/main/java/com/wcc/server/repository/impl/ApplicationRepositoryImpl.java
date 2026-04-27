package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.server.mapper.ApplicationMapper;
import com.wcc.server.repository.ApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplicationRepositoryImpl extends ServiceImpl<ApplicationMapper, ApplicationMapper> implements ApplicationRepository {
}
