package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.PrivacyBlacklist;
import com.wcc.server.mapper.PrivacyBlacklistMapper;
import com.wcc.server.repository.PrivacyBlacklistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PrivacyBlacklistRepositoryImpl extends ServiceImpl<PrivacyBlacklistMapper,PrivacyBlacklist> implements PrivacyBlacklistRepository {
}
