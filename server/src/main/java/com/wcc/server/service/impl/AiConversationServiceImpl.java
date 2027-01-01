package com.wcc.server.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiHistoryQueryDTO;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.client.AiPythonClient;
import com.wcc.server.service.AiConversationService;
import com.wcc.server.service.ResumeConversations;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AiConversationServiceImpl implements AiConversationService {
    private final ResumeRepository resumes;
    private final AiPythonClient python;
    private final ResumeConversations conversations;

    public JsonNode query(String action, Long resumeId, Long id, String title, String model, Long before) {
        Long uid = UserContext.getUserId();
        if (resumeId<=0 || (id!=null && id<=0) || (before!=null && before<=0)
                || (model!=null && !model.matches("[A-Z][A-Z0-9_]{0,63}"))
                || ("rename".equals(action) && (title==null || title.isBlank() || title.length()>80)))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        var resume = resumes.getById(resumeId);
        if (resume==null || resume.getIsDeleted()!=0 || !uid.equals(resume.getUserId()))
            throw new BaseException(ErrorCode.NOT_FOUND);
        boolean list="list".equals(action);
        if (!list) conversations.check(uid,resumeId,id);
        var result=python.conversations(new AiHistoryQueryDTO(action, uid.toString(), resumeId.toString(),
                Objects.toString(id,null), title, model, Objects.toString(before,null),
                list ? conversations.ids(uid,resumeId) : java.util.List.of()));
        if ("delete".equals(action)) conversations.remove(uid,resumeId,id);
        return result;
    }
}
