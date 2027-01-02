package com.wcc.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiChatStopDTO;
import com.wcc.pojo.dto.AiJobContextDTO;
import com.wcc.pojo.dto.AiRecommendInternalDTO;
import com.wcc.pojo.dto.AiRecommendStepDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.pojo.vo.AiChatStopVO;
import com.wcc.server.client.AiPythonClient;
import com.wcc.server.client.AiServiceException;
import com.wcc.server.config.properties.AiServiceProperties;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.sse.AiSseRelay;
import com.wcc.server.sse.AiStreamContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 新建简历「AI 分步推荐」单步业务编排服务：
 * - 强制要求简历已关联有效在用岗位（未关联或已归档一律 400 拒绝无方向推荐）；
 * - 组装岗位 JD（无 notes）、当前模块对应脱敏基础简历素材（BASIC 绝不读 info）与前序滚动上下文，
 *   复用统一 SSE 通道透传 Python 分步推荐接口。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiRecommendService {

    private static final Set<ModuleTypeEnum> RECOMMENDABLE_MODULES = EnumSet.of(
            ModuleTypeEnum.BASIC,
            ModuleTypeEnum.SUMMARY,
            ModuleTypeEnum.EDU,
            ModuleTypeEnum.WORK,
            ModuleTypeEnum.INTERN,
            ModuleTypeEnum.PROJECT,
            ModuleTypeEnum.OPENSOURCE,
            ModuleTypeEnum.SKILL,
            ModuleTypeEnum.HONORS
    );

    private static final Map<ModuleTypeEnum, ProfileCategoryEnum> MATERIAL_CATEGORY = new EnumMap<>(ModuleTypeEnum.class);
    static {
        MATERIAL_CATEGORY.put(ModuleTypeEnum.SUMMARY, ProfileCategoryEnum.SUMMARY);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.EDU, ProfileCategoryEnum.EDUCATION);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.WORK, ProfileCategoryEnum.WORK);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.INTERN, ProfileCategoryEnum.INTERN);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.PROJECT, ProfileCategoryEnum.PROJECT);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.OPENSOURCE, ProfileCategoryEnum.OPENSOURCE);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.SKILL, ProfileCategoryEnum.SKILLS);
        MATERIAL_CATEGORY.put(ModuleTypeEnum.HONORS, ProfileCategoryEnum.HONORS);
    }

    private final ResumeRepository resumes;
    private final AiContextReadService aiContext;
    private final AiSettingsService aiSettings;
    private final AiPythonClient python;
    private final AiServiceProperties config;
    private final ThreadPoolTaskExecutor aiStreamExecutor;
    private final AiSseRelay relay;
    private final ObjectMapper json;

    public SseEmitter step(Long uid, AiRecommendStepDTO dto) {
        if (dto == null || dto.resumeId() == null || dto.moduleType() == null || dto.moduleType().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缺少分步推荐参数");
        }
        ModuleTypeEnum targetModule = parseRecommendModule(dto.moduleType());

        Resume resume = resumes.getById(dto.resumeId());
        if (resume == null || resume.getIsDeleted() != 0 || !Objects.equals(uid, resume.getUserId())) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }

        // 强制校验必须已关联在用岗位（未关联 / 已归档直接拒绝无方向推荐）
        AiJobContextDTO job = aiContext.readJobContext(uid, resume.getJobId(), true)
                .orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT, "请先为简历关联目标岗位后再使用 AI 分步推荐"));

        String modelCode = resolveModelCode(uid, dto.modelCode());
        List<Map<String, Object>> materials = loadStepMaterials(uid, targetModule);
        List<AiRecommendStepDTO.ConfirmedModule> cleanedConfirmed = sanitizeConfirmedModules(dto.confirmedModules());

        String requestId = UUID.randomUUID().toString();
        AiRecommendInternalDTO payload = new AiRecommendInternalDTO(
                requestId,
                uid.toString(),
                resume.getId().toString(),
                modelCode,
                targetModule.name(),
                job,
                materials,
                cleanedConfirmed
        );
        log.info("AI recommend step accepted requestId={} resumeId={} module={}",
                requestId, resume.getId(), targetModule.name());
        return forward(uid, requestId, payload);
    }

    public AiChatStopVO stop(Long uid, AiChatStopDTO dto) {
        if (dto == null || dto.requestId() == null || !dto.requestId().matches("[a-f0-9-]{36}")) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请求标识格式不正确");
        }
        return python.stopRecommend(dto.requestId(), uid);
    }

    private ModuleTypeEnum parseRecommendModule(String raw) {
        try {
            ModuleTypeEnum kind = ModuleTypeEnum.valueOf(raw.strip());
            if (!RECOMMENDABLE_MODULES.contains(kind)) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "该模块不支持 AI 分步推荐");
            }
            return kind;
        } catch (IllegalArgumentException ex) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的推荐模块类型：" + raw);
        }
    }

    private String resolveModelCode(Long uid, String requested) {
        if (requested != null && !requested.isBlank()) {
            String code = requested.strip();
            if (!code.matches("[A-Z][A-Z0-9_]{0,63}")) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模型编码格式不正确");
            }
            return code;
        }
        String defaultCode = aiSettings.runtimeModels(uid).defaultModelCode();
        if (defaultCode == null || defaultCode.isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请先在个人设置中启用至少一个 AI 模型");
        }
        return defaultCode;
    }

    private List<Map<String, Object>> loadStepMaterials(Long uid, ModuleTypeEnum targetModule) {
        // BASIC 仅根据 JD 生成求职意向，绝不读取基础简历 profile_item(info)
        ProfileCategoryEnum category = MATERIAL_CATEGORY.get(targetModule);
        if (category == null) {
            return List.of();
        }
        return aiContext.readMaskedProfileItems(uid, List.of(category))
                .getOrDefault(category.getKey(), List.of());
    }

    private List<AiRecommendStepDTO.ConfirmedModule> sanitizeConfirmedModules(
            List<AiRecommendStepDTO.ConfirmedModule> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return List.of();
        }
        if (rawList.size() > RECOMMENDABLE_MODULES.size()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "已确认模块数量超出上限");
        }
        List<AiRecommendStepDTO.ConfirmedModule> cleaned = new ArrayList<>(rawList.size());
        for (AiRecommendStepDTO.ConfirmedModule item : rawList) {
            if (item == null || item.moduleType() == null || item.data() == null) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "已确认模块上下文格式不正确");
            }
            ModuleTypeEnum kind = parseRecommendModule(item.moduleType());
            Map<String, Object> masked = ResumeReadService.cleanModuleData(kind, json.valueToTree(item.data()));
            cleaned.add(new AiRecommendStepDTO.ConfirmedModule(kind.name(), masked));
        }
        return cleaned;
    }

    private SseEmitter forward(Long uid, String requestId, AiRecommendInternalDTO payload) {
        var emitter = new SseEmitter(config.getSseTimeout().toMillis());
        var ctx = new AiStreamContext(uid, emitter);
        emitter.onCompletion(ctx::disconnect);
        emitter.onTimeout(ctx::disconnect);
        emitter.onError(e -> ctx.disconnect());
        aiStreamExecutor.execute(() -> {
            try (var stream = python.recommendStep(payload)) {
                log.info("AI recommend stream started requestId={}", requestId);
                relay.relay(ctx, stream);
                log.info("AI recommend stream ended requestId={}", requestId);
            } catch (Exception ex) {
                log.warn("AI recommend stream failed requestId={} type={}",
                        requestId, ex.getClass().getSimpleName());
                if (!ctx.finished.get()) {
                    try {
                        var error = ex instanceof AiServiceException ai
                                ? Map.of("code", ai.getAiCode(), "message", ai.getMessage())
                                : Map.of("code", "STREAM_INTERRUPTED", "message", "AI 推荐连接中断，请重试");
                        emitter.send(SseEmitter.event().name("error").data(error));
                    } catch (Exception ignored) {
                        ctx.disconnect();
                    }
                }
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }
}
