package com.wcc.server.service;

import com.wcc.pojo.dto.*;
import com.wcc.pojo.vo.*;

public interface AiModelService {
    java.util.List<AiModelVO> models(Long userId);
}
