package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.ProfileItem;
import com.wcc.server.mapper.ProfileItemMapper;
import com.wcc.server.repository.ProfileItemRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileItemRepositoryImpl
        extends ServiceImpl<ProfileItemMapper, ProfileItem>
        implements ProfileItemRepository {
}
