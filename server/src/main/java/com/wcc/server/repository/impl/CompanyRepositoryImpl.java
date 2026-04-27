package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.Company;
import com.wcc.server.mapper.CompanyMapper;
import com.wcc.server.repository.CompanyRepository;
import io.swagger.v3.oas.annotations.servers.Server;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CompanyRepositoryImpl extends ServiceImpl<CompanyMapper, Company> implements CompanyRepository {
}
