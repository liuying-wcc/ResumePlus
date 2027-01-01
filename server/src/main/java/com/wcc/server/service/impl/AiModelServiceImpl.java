package com.wcc.server.service.impl;

import com.wcc.server.client.AiPythonClient;
import com.wcc.server.service.AiModelService;
import com.wcc.pojo.vo.AiModelVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiModelServiceImpl implements AiModelService {
    private final AiPythonClient client;

    public List<AiModelVO> models(Long userId) {
        return client.models(userId);
    }
}
