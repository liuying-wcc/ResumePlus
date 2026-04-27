package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.PayOrder;
import com.wcc.server.mapper.PayOrderMapper;
import com.wcc.server.repository.PayOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PayOrderRepositoryImpl extends ServiceImpl<PayOrderMapper,PayOrder> implements PayOrderRepository {
}
