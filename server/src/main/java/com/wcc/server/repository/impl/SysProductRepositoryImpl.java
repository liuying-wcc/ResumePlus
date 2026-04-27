package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.SysProduct;
import com.wcc.server.mapper.SysProductMapper;
import com.wcc.server.repository.SysProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SysProductRepositoryImpl extends ServiceImpl<SysProductMapper,SysProduct> implements SysProductRepository {
}
