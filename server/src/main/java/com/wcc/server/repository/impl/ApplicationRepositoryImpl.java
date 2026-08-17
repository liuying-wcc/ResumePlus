package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Application;
import com.wcc.server.mapper.ApplicationMapper;
import com.wcc.server.repository.ApplicationRepository;
import org.springframework.stereotype.Service;

@Service
public class ApplicationRepositoryImpl extends ServiceImpl<ApplicationMapper, Application> implements ApplicationRepository {
}
