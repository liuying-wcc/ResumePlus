package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.SysDictionary;
import com.wcc.server.mapper.SysDictionaryMapper;
import com.wcc.server.repository.SysDictionaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SysDictionaryRepositoryImpl extends ServiceImpl<SysDictionaryMapper, SysDictionary> implements SysDictionaryRepository {
}
