package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Template;
import com.wcc.server.mapper.TemplateMapper;
import com.wcc.server.repository.TemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TemplateRepositoryImpl extends ServiceImpl<TemplateMapper,Template> implements TemplateRepository {
}
