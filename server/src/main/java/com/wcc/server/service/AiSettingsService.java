package com.wcc.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiModelSaveDTO;
import com.wcc.pojo.dto.AiProviderKeyDTO;
import com.wcc.pojo.dto.AiProviderSaveDTO;
import com.wcc.pojo.entity.AiModel;
import com.wcc.pojo.entity.AiProvider;
import com.wcc.pojo.vo.AiModelTestVO;
import com.wcc.pojo.vo.AiRuntimeModelsVO;
import com.wcc.pojo.vo.AiSettingsVO;
import com.wcc.server.client.AiPythonClient;
import com.wcc.server.mapper.AiModelMapper;
import com.wcc.server.mapper.AiProviderMapper;
import com.wcc.server.security.AiCryptoService;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 个人设置 · AI 供应商、加密密钥、模型与手动连接测试管理服务。
 * 协议统一为 OpenAI 兼容 Chat Completions（openai_chat），公开定价统一由 model_pricing.yaml 维护。
 */
@Service
@RequiredArgsConstructor
public class AiSettingsService {

    private static final String PROTOCOL_OPENAI_CHAT = "openai_chat";
    private static final String TEST_UNTESTED = "untested";
    private static final String TEST_PASSED = "passed";
    private static final String TEST_FAILED = "failed";

    private static final int DEFAULT_CONTEXT_LIMIT = 128000;
    private static final int DEFAULT_MAX_OUTPUT_TOKENS = 8192;
    private static final int MIN_CONTEXT_LIMIT = 1024;
    private static final int MAX_CONTEXT_LIMIT = 20_000_000;
    private static final int MIN_OUTPUT_TOKENS = 128;

    private record BuiltinProviderSeed(String code, String name, String baseUrl, int sortOrder) {}
    private record BuiltinModelSeed(String providerCode, String code, String name, String modelId,
                                    int contextLimit, int maxOutputTokens, boolean isDefault, int sortOrder) {}

    private static final List<BuiltinProviderSeed> BUILTIN_PROVIDERS = List.of(
            new BuiltinProviderSeed("DEEPSEEK", "DeepSeek", "https://api.deepseek.com/beta", 10),
            new BuiltinProviderSeed("QWEN", "通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", 20),
            new BuiltinProviderSeed("GLM", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4/", 30)
    );

    private static final List<BuiltinModelSeed> BUILTIN_MODELS = List.of(
            new BuiltinModelSeed("DEEPSEEK", "DS_V41_FLASH", "DeepSeek-V4.1-Flash", "deepseek-flash", 1000000, 16384, true, 10),
            new BuiltinModelSeed("DEEPSEEK", "DS_V4_PRO", "DeepSeek-V4-Pro", "deepseek-v4-pro", 1000000, 16384, false, 20),
            new BuiltinModelSeed("QWEN", "QWEN4_MAX", "Qwen4-Max", "qwen4-max", 1000000, 16384, false, 10),
            new BuiltinModelSeed("QWEN", "QWEN38_MAX", "Qwen3.8-Max", "qwen3.8-max", 1000000, 16384, false, 20),
            new BuiltinModelSeed("QWEN", "QWEN38_FLASH", "Qwen3.8-Flash", "qwen3.8-flash", 1000000, 16384, false, 30),
            new BuiltinModelSeed("GLM", "GLM54", "GLM-5.4", "glm-5.4", 1000000, 16384, false, 10),
            new BuiltinModelSeed("GLM", "GLM53", "GLM-5.3", "glm-5.3", 1000000, 16384, false, 20),
            new BuiltinModelSeed("GLM", "GLM53_FLASH", "GLM-5.3-Flash", "glm-5.3-flash", 1000000, 16384, false, 30)
    );

    private final AiProviderMapper providerMapper;
    private final AiModelMapper modelMapper;
    private final AiCryptoService crypto;
    private final AiPythonClient pythonClient;
    private final JdbcTemplate jdbcTemplate;

    /** 兜底：若全新库在 V7 迁移后才由 OwnerBootstrap 创建本机所有者，则自动初始化内置供应商与模型。 */
    @Transactional
    public void ensureBuiltins(long userId) {
        Long count = providerMapper.selectCount(new LambdaQueryWrapper<AiProvider>()
                .eq(AiProvider::getUserId, userId));
        if (count != null && count > 0) {
            return;
        }
        Map<String, Long> providerIds = new LinkedHashMap<>();
        for (BuiltinProviderSeed seed : BUILTIN_PROVIDERS) {
            AiProvider provider = AiProvider.builder()
                    .userId(userId)
                    .providerCode(seed.code())
                    .name(seed.name())
                    .builtin(true)
                    .protocol(PROTOCOL_OPENAI_CHAT)
                    .baseUrl(seed.baseUrl())
                    .sortOrder(seed.sortOrder())
                    .build();
            providerMapper.insert(provider);
            providerIds.put(seed.code(), provider.getId());
        }
        for (BuiltinModelSeed seed : BUILTIN_MODELS) {
            AiModel model = AiModel.builder()
                    .userId(userId)
                    .providerId(providerIds.get(seed.providerCode()))
                    .modelCode(seed.code())
                    .modelName(seed.name())
                    .modelId(seed.modelId())
                    .builtin(true)
                    .contextLimit(seed.contextLimit())
                    .maxOutputTokens(seed.maxOutputTokens())
                    .enabled(true)
                    .isDefault(seed.isDefault())
                    .lastTestStatus(TEST_UNTESTED)
                    .sortOrder(seed.sortOrder())
                    .build();
            modelMapper.insert(model);
        }
    }

    public AiSettingsVO getSettings(long userId) {
        ensureBuiltins(userId);
        List<AiProvider> providers = listUserProviders(userId);
        List<AiModel> models = listUserModels(userId);
        Optional<Map<String, Boolean>> envProbe = pythonClient.envStatus();
        boolean aiReachable = envProbe.isPresent();
        Map<String, Boolean> envFlags = envProbe.orElse(Map.of());

        Map<Long, List<AiModel>> byProvider = models.stream()
                .collect(Collectors.groupingBy(AiModel::getProviderId, LinkedHashMap::new, Collectors.toList()));

        AiModel defaultModel = models.stream()
                .filter(m -> Boolean.TRUE.equals(m.getIsDefault()))
                .findFirst()
                .orElse(null);

        List<AiSettingsVO.ProviderVO> providerVos = new ArrayList<>(providers.size());
        for (AiProvider p : providers) {
            boolean hasDbKey = p.getApiKeyCiphertext() != null && !p.getApiKeyCiphertext().isBlank();
            boolean hasEnvKey = Boolean.TRUE.equals(p.getBuiltin())
                    && Boolean.TRUE.equals(envFlags.get(p.getProviderCode()));
            String keySource = hasDbKey ? "db" : (hasEnvKey ? "env" : "none");
            List<AiSettingsVO.ModelVO> modelVos = byProvider.getOrDefault(p.getId(), List.of()).stream()
                    .map(m -> toModelVO(m, p.getProviderCode()))
                    .toList();
            providerVos.add(new AiSettingsVO.ProviderVO(
                    p.getId(),
                    p.getProviderCode(),
                    p.getName(),
                    Boolean.TRUE.equals(p.getBuiltin()),
                    p.getProtocol(),
                    p.getBaseUrl(),
                    keySource,
                    !"none".equals(keySource),
                    hasDbKey,
                    hasEnvKey,
                    p.getSortOrder() == null ? 0 : p.getSortOrder(),
                    modelVos
            ));
        }

        return new AiSettingsVO(
                defaultModel == null ? null : defaultModel.getModelCode(),
                defaultModel == null ? null : defaultModel.getModelName(),
                crypto.isConfigured(),
                aiReachable,
                providerVos
        );
    }

    @Transactional
    public Long createProvider(long userId, AiProviderSaveDTO dto) {
        ensureBuiltins(userId);
        if (dto == null) {
            throw invalid("请填写供应商信息");
        }
        String name = normalizeName(dto.name(), "供应商名称", 80);
        String baseUrl = normalizeBaseUrl(dto.baseUrl());
        checkDuplicateProviderName(userId, name, null);

        Integer maxSort = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(sort_order), 0) FROM ai_provider WHERE user_id = ?",
                Integer.class, userId);
        int nextSort = (maxSort == null ? 0 : maxSort) + 10;

        AiProvider provider = AiProvider.builder()
                .userId(userId)
                .providerCode(generateCode("CUSTOM_"))
                .name(name)
                .builtin(false)
                .protocol(PROTOCOL_OPENAI_CHAT)
                .baseUrl(baseUrl)
                .sortOrder(nextSort)
                .build();
        providerMapper.insert(provider);
        return provider.getId();
    }

    @Transactional
    public void updateProvider(long userId, long providerId, AiProviderSaveDTO dto) {
        if (dto == null) {
            throw invalid("请填写供应商信息");
        }
        AiProvider provider = requireProvider(userId, providerId);
        String baseUrl = normalizeBaseUrl(dto.baseUrl());
        String newName = Boolean.TRUE.equals(provider.getBuiltin())
                ? provider.getName()
                : normalizeName(dto.name(), "供应商名称", 80);
        if (!Boolean.TRUE.equals(provider.getBuiltin())) {
            checkDuplicateProviderName(userId, newName, providerId);
        }

        boolean urlChanged = !Objects.equals(provider.getBaseUrl(), baseUrl);
        providerMapper.update(null, new LambdaUpdateWrapper<AiProvider>()
                .eq(AiProvider::getId, providerId)
                .eq(AiProvider::getUserId, userId)
                .set(AiProvider::getName, newName)
                .set(AiProvider::getBaseUrl, baseUrl));
        if (urlChanged) {
            resetProviderModelsTestStatus(userId, providerId);
        }
    }

    @Transactional
    public void deleteProvider(long userId, long providerId) {
        AiProvider provider = requireProvider(userId, providerId);
        if (Boolean.TRUE.equals(provider.getBuiltin())) {
            throw invalid("内置供应商不可删除");
        }
        lockUserModels(userId);
        boolean hadDefault = modelMapper.selectCount(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getProviderId, providerId)
                .eq(AiModel::getIsDefault, true)) > 0;

        providerMapper.delete(new LambdaQueryWrapper<AiProvider>()
                .eq(AiProvider::getId, providerId)
                .eq(AiProvider::getUserId, userId));

        if (hadDefault) {
            promoteFirstEnabledAsDefault(userId);
        }
    }

    @Transactional
    public void updateApiKey(long userId, long providerId, AiProviderKeyDTO dto) {
        requireProvider(userId, providerId);
        if (dto == null) {
            throw invalid("请输入 API Key");
        }
        String rawKey = normalizeApiKey(dto.apiKey());
        String ciphertext = crypto.encrypt(userId, providerId, rawKey);
        providerMapper.update(null, new LambdaUpdateWrapper<AiProvider>()
                .eq(AiProvider::getId, providerId)
                .eq(AiProvider::getUserId, userId)
                .set(AiProvider::getApiKeyCiphertext, ciphertext));
        resetProviderModelsTestStatus(userId, providerId);
    }

    @Transactional
    public void clearApiKey(long userId, long providerId) {
        requireProvider(userId, providerId);
        providerMapper.update(null, new LambdaUpdateWrapper<AiProvider>()
                .eq(AiProvider::getId, providerId)
                .eq(AiProvider::getUserId, userId)
                .set(AiProvider::getApiKeyCiphertext, null));
        resetProviderModelsTestStatus(userId, providerId);
    }

    @Transactional
    public Long createModel(long userId, long providerId, AiModelSaveDTO dto) {
        requireProvider(userId, providerId);
        if (dto == null) {
            throw invalid("请填写模型信息");
        }
        String modelName = normalizeName(dto.modelName(), "模型名称", 100);
        String modelId = normalizeModelId(dto.modelId());
        int contextLimit = dto.contextLimit() == null ? DEFAULT_CONTEXT_LIMIT : dto.contextLimit();
        int maxOutput = dto.maxOutputTokens() == null
                ? Math.min(DEFAULT_MAX_OUTPUT_TOKENS, Math.max(MIN_OUTPUT_TOKENS, contextLimit / 4))
                : dto.maxOutputTokens();
        validateTokenLimits(contextLimit, maxOutput);
        checkDuplicateModelId(userId, providerId, modelId, null);

        lockUserModels(userId);
        boolean hasDefault = modelMapper.selectCount(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getIsDefault, true)) > 0;

        Integer maxSort = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(sort_order), 0) FROM ai_model WHERE provider_id = ?",
                Integer.class, providerId);
        int nextSort = (maxSort == null ? 0 : maxSort) + 10;

        AiModel model = AiModel.builder()
                .userId(userId)
                .providerId(providerId)
                .modelCode(generateCode("M_"))
                .modelName(modelName)
                .modelId(modelId)
                .builtin(false)
                .contextLimit(contextLimit)
                .maxOutputTokens(maxOutput)
                .enabled(true)
                .isDefault(!hasDefault)
                .lastTestStatus(TEST_UNTESTED)
                .sortOrder(nextSort)
                .build();
        modelMapper.insert(model);
        return model.getId();
    }

    @Transactional
    public void updateModel(long userId, long modelId, AiModelSaveDTO dto) {
        if (dto == null) {
            throw invalid("请填写模型信息");
        }
        AiModel existing = requireModel(userId, modelId);
        String modelName = normalizeName(dto.modelName(), "模型名称", 100);
        String upstreamId = Boolean.TRUE.equals(existing.getBuiltin())
                ? existing.getModelId()
                : normalizeModelId(dto.modelId());
        int contextLimit = dto.contextLimit() == null ? existing.getContextLimit() : dto.contextLimit();
        int maxOutput = dto.maxOutputTokens() == null ? existing.getMaxOutputTokens() : dto.maxOutputTokens();
        validateTokenLimits(contextLimit, maxOutput);
        if (!Boolean.TRUE.equals(existing.getBuiltin())) {
            checkDuplicateModelId(userId, existing.getProviderId(), upstreamId, modelId);
        }

        boolean upstreamChanged = !Objects.equals(existing.getModelId(), upstreamId);
        LambdaUpdateWrapper<AiModel> update = new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getUserId, userId)
                .set(AiModel::getModelName, modelName)
                .set(AiModel::getModelId, upstreamId)
                .set(AiModel::getContextLimit, contextLimit)
                .set(AiModel::getMaxOutputTokens, maxOutput);
        if (upstreamChanged) {
            update.set(AiModel::getLastTestStatus, TEST_UNTESTED)
                    .set(AiModel::getLastTestedAt, null)
                    .set(AiModel::getLastTestError, null);
        }
        modelMapper.update(null, update);
    }

    @Transactional
    public void deleteModel(long userId, long modelId) {
        lockUserModels(userId);
        AiModel existing = requireModel(userId, modelId);
        if (Boolean.TRUE.equals(existing.getBuiltin())) {
            throw invalid("内置模型不可删除");
        }
        boolean wasDefault = Boolean.TRUE.equals(existing.getIsDefault());
        modelMapper.delete(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getUserId, userId));
        if (wasDefault) {
            promoteFirstEnabledAsDefault(userId);
        }
    }

    @Transactional
    public void toggleModelEnabled(long userId, long modelId, boolean enabled) {
        lockUserModels(userId);
        AiModel existing = requireModel(userId, modelId);
        boolean currentEnabled = Boolean.TRUE.equals(existing.getEnabled());
        if (currentEnabled == enabled) {
            return;
        }
        if (!enabled) {
            boolean wasDefault = Boolean.TRUE.equals(existing.getIsDefault());
            modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                    .eq(AiModel::getId, modelId)
                    .eq(AiModel::getUserId, userId)
                    .set(AiModel::getEnabled, false)
                    .set(AiModel::getIsDefault, false));
            if (wasDefault) {
                promoteFirstEnabledAsDefault(userId);
            }
        } else {
            boolean hasDefault = modelMapper.selectCount(new LambdaQueryWrapper<AiModel>()
                    .eq(AiModel::getUserId, userId)
                    .eq(AiModel::getIsDefault, true)) > 0;
            modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                    .eq(AiModel::getId, modelId)
                    .eq(AiModel::getUserId, userId)
                    .set(AiModel::getEnabled, true)
                    .set(AiModel::getIsDefault, !hasDefault));
        }
    }

    @Transactional
    public void setDefaultModel(long userId, long modelId) {
        lockUserModels(userId);
        AiModel target = requireModel(userId, modelId);
        if (!Boolean.TRUE.equals(target.getEnabled())) {
            throw invalid("请先启用该模型，再设为默认模型");
        }
        if (Boolean.TRUE.equals(target.getIsDefault())) {
            return;
        }
        modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getIsDefault, true)
                .set(AiModel::getIsDefault, false));
        modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getUserId, userId)
                .set(AiModel::getIsDefault, true));
    }

    /**
     * 手动单模型连接测试（刻意不在网络探测期间持有数据库事务，且不写入 ai_run / ai_model_call）。
     */
    public AiModelTestVO testModel(long userId, long modelId) {
        AiModel model = requireModel(userId, modelId);
        AiProvider provider = requireProvider(userId, model.getProviderId());
        String decryptedKey = (provider.getApiKeyCiphertext() != null && !provider.getApiKeyCiphertext().isBlank())
                ? crypto.decrypt(userId, provider.getId(), provider.getApiKeyCiphertext())
                : null;
        if (decryptedKey == null && !Boolean.TRUE.equals(provider.getBuiltin())) {
            throw invalid("请先配置该供应商的 API Key");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerCode", provider.getProviderCode());
        payload.put("builtinProvider", Boolean.TRUE.equals(provider.getBuiltin()));
        payload.put("protocol", provider.getProtocol());
        payload.put("baseUrl", provider.getBaseUrl());
        payload.put("modelId", model.getModelId());
        payload.put("apiKey", decryptedKey);

        JsonNode result = pythonClient.testModel(payload);
        boolean ok = result.path("ok").asBoolean(false);
        String errorCode = textOrNull(result.path("errorCode"));
        String errorMessage = textOrNull(result.path("errorMessage"));
        Long latencyMs = result.hasNonNull("latencyMs") ? result.path("latencyMs").asLong() : null;

        if (!ok && "MODEL_KEY_MISSING".equals(errorCode)) {
            throw invalid("请先配置该供应商的 API Key");
        }

        String status = ok ? TEST_PASSED : TEST_FAILED;
        String storedError = ok ? null : truncate(
                errorMessage != null ? errorMessage : "连接测试失败，请检查接口地址、密钥与模型标识", 255);
        LocalDateTime testedAt = LocalDateTime.now();

        modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getUserId, userId)
                .set(AiModel::getLastTestStatus, status)
                .set(AiModel::getLastTestedAt, testedAt)
                .set(AiModel::getLastTestError, storedError));

        return new AiModelTestVO(modelId, ok, status, latencyMs, errorCode, storedError, testedAt);
    }

    /** 供 Python AI 服务通过受保护内部接口实时拉取本机所有启用模型及解密后的密钥。 */
    public AiRuntimeModelsVO runtimeModels(Long requestedUserId) {
        Long userId = requestedUserId != null ? requestedUserId : resolveOwnerId();
        if (userId == null) {
            return new AiRuntimeModelsVO(null, List.of());
        }
        ensureBuiltins(userId);
        List<AiProvider> providers = listUserProviders(userId);
        Map<Long, AiProvider> providerById = providers.stream()
                .collect(Collectors.toMap(AiProvider::getId, p -> p));
        Map<Long, String> decryptedKeys = new LinkedHashMap<>();
        for (AiProvider provider : providers) {
            if (provider.getApiKeyCiphertext() != null && !provider.getApiKeyCiphertext().isBlank()) {
                if (crypto.isConfigured()) {
                    decryptedKeys.put(provider.getId(),
                            crypto.decrypt(userId, provider.getId(), provider.getApiKeyCiphertext()));
                }
            }
        }

        List<AiModel> enabledModels = modelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getEnabled, true)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId));

        // 按供应商排序再按模型排序输出，与设置页视觉顺序一致
        Map<Long, Integer> providerRank = new LinkedHashMap<>();
        for (int i = 0; i < providers.size(); i++) {
            providerRank.put(providers.get(i).getId(), i);
        }
        enabledModels.sort((a, b) -> {
            int cmp = Integer.compare(
                    providerRank.getOrDefault(a.getProviderId(), Integer.MAX_VALUE),
                    providerRank.getOrDefault(b.getProviderId(), Integer.MAX_VALUE));
            if (cmp != 0) return cmp;
            int sa = a.getSortOrder() == null ? 0 : a.getSortOrder();
            int sb = b.getSortOrder() == null ? 0 : b.getSortOrder();
            cmp = Integer.compare(sa, sb);
            return cmp != 0 ? cmp : Long.compare(a.getId(), b.getId());
        });

        String defaultCode = null;
        List<AiRuntimeModelsVO.RuntimeModel> items = new ArrayList<>(enabledModels.size());
        for (AiModel model : enabledModels) {
            AiProvider provider = providerById.get(model.getProviderId());
            if (provider == null) continue;
            boolean isDefault = Boolean.TRUE.equals(model.getIsDefault());
            if (isDefault) {
                defaultCode = model.getModelCode();
            }
            items.add(new AiRuntimeModelsVO.RuntimeModel(
                    model.getModelCode(),
                    model.getModelName(),
                    model.getModelId(),
                    provider.getProviderCode(),
                    Boolean.TRUE.equals(provider.getBuiltin()),
                    provider.getProtocol(),
                    provider.getBaseUrl(),
                    decryptedKeys.get(provider.getId()),
                    model.getContextLimit(),
                    model.getMaxOutputTokens(),
                    isDefault
            ));
        }
        return new AiRuntimeModelsVO(defaultCode, items);
    }

    private Long resolveOwnerId() {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM sys_user WHERE owner_slot = 1 AND status = 1 AND is_deleted = 0 LIMIT 1",
                Long.class);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private List<AiProvider> listUserProviders(long userId) {
        return providerMapper.selectList(new LambdaQueryWrapper<AiProvider>()
                .eq(AiProvider::getUserId, userId)
                .orderByAsc(AiProvider::getSortOrder)
                .orderByAsc(AiProvider::getId));
    }

    private List<AiModel> listUserModels(long userId) {
        return modelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId));
    }

    private AiProvider requireProvider(long userId, long providerId) {
        AiProvider provider = providerMapper.selectOne(new LambdaQueryWrapper<AiProvider>()
                .eq(AiProvider::getId, providerId)
                .eq(AiProvider::getUserId, userId));
        if (provider == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "找不到对应的模型供应商");
        }
        return provider;
    }

    private AiModel requireModel(long userId, long modelId) {
        AiModel model = modelMapper.selectOne(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getUserId, userId));
        if (model == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "找不到对应的模型配置");
        }
        return model;
    }

    private void lockUserModels(long userId) {
        jdbcTemplate.queryForList("SELECT id FROM ai_model WHERE user_id = ? FOR UPDATE", Long.class, userId);
    }

    private void promoteFirstEnabledAsDefault(long userId) {
        List<AiProvider> providers = listUserProviders(userId);
        List<AiModel> enabled = modelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getEnabled, true)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId));
        if (enabled.isEmpty()) {
            return;
        }
        Map<Long, Integer> rank = new LinkedHashMap<>();
        for (int i = 0; i < providers.size(); i++) {
            rank.put(providers.get(i).getId(), i);
        }
        enabled.sort((a, b) -> {
            int cmp = Integer.compare(
                    rank.getOrDefault(a.getProviderId(), Integer.MAX_VALUE),
                    rank.getOrDefault(b.getProviderId(), Integer.MAX_VALUE));
            if (cmp != 0) return cmp;
            int sa = a.getSortOrder() == null ? 0 : a.getSortOrder();
            int sb = b.getSortOrder() == null ? 0 : b.getSortOrder();
            cmp = Integer.compare(sa, sb);
            return cmp != 0 ? cmp : Long.compare(a.getId(), b.getId());
        });
        AiModel candidate = enabled.get(0);
        modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getId, candidate.getId())
                .eq(AiModel::getUserId, userId)
                .set(AiModel::getIsDefault, true));
    }

    private void resetProviderModelsTestStatus(long userId, long providerId) {
        modelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getProviderId, providerId)
                .set(AiModel::getLastTestStatus, TEST_UNTESTED)
                .set(AiModel::getLastTestedAt, null)
                .set(AiModel::getLastTestError, null));
    }

    private void checkDuplicateProviderName(long userId, String name, Long excludeId) {
        List<AiProvider> all = listUserProviders(userId);
        for (AiProvider p : all) {
            if (excludeId != null && excludeId.equals(p.getId())) continue;
            if (p.getName() != null && p.getName().equalsIgnoreCase(name)) {
                throw new BaseException(ErrorCode.DUPLICATE_NAME, "已存在同名供应商：" + name);
            }
        }
    }

    private void checkDuplicateModelId(long userId, long providerId, String upstreamModelId, Long excludeId) {
        List<AiModel> existing = modelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .eq(AiModel::getProviderId, providerId));
        for (AiModel m : existing) {
            if (excludeId != null && excludeId.equals(m.getId())) continue;
            if (m.getModelId() != null && m.getModelId().equalsIgnoreCase(upstreamModelId)) {
                throw new BaseException(ErrorCode.DUPLICATE_NAME, "该供应商下已存在相同模型标识：" + upstreamModelId);
            }
        }
    }

    private static AiSettingsVO.ModelVO toModelVO(AiModel m, String providerCode) {
        return new AiSettingsVO.ModelVO(
                m.getId(),
                m.getProviderId(),
                providerCode,
                m.getModelCode(),
                m.getModelName(),
                m.getModelId(),
                Boolean.TRUE.equals(m.getBuiltin()),
                m.getContextLimit(),
                m.getMaxOutputTokens(),
                Boolean.TRUE.equals(m.getEnabled()),
                Boolean.TRUE.equals(m.getIsDefault()),
                m.getLastTestStatus() == null ? TEST_UNTESTED : m.getLastTestStatus(),
                m.getLastTestedAt(),
                m.getLastTestError(),
                m.getSortOrder() == null ? 0 : m.getSortOrder()
        );
    }

    private static String normalizeName(String raw, String label, int maxLen) {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty()) {
            throw invalid("请填写" + label);
        }
        if (s.length() > maxLen) {
            throw invalid(label + "不能超过 " + maxLen + " 个字符");
        }
        return s;
    }

    private static String normalizeModelId(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty() || s.length() > 128 || !s.matches("^[!-~]{1,128}$")) {
            throw invalid("请填写有效的模型标识（仅支持不含空格的可见 ASCII 字符，最长 128 位）");
        }
        return s;
    }

    private static String normalizeApiKey(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty() || s.length() > 512 || !s.matches("^[!-~]{1,512}$")) {
            throw invalid("请填写有效的 API Key（不能包含空格或换行，最长 512 位）");
        }
        return s;
    }

    private static String normalizeBaseUrl(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty() || s.length() > 255 || s.contains("?") || s.contains("#") || s.contains("@")
                || s.chars().anyMatch(Character::isWhitespace)) {
            throw invalid("请填写有效的接口地址（不含查询参数、锚点或内嵌凭据）");
        }
        try {
            URI uri = URI.create(s);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank() || uri.getUserInfo() != null) {
                throw new IllegalArgumentException();
            }
            if ("https".equalsIgnoreCase(scheme)) {
                return s;
            }
            if ("http".equalsIgnoreCase(scheme) && isLoopbackHost(host)) {
                return s;
            }
            throw invalid("远程接口地址必须使用 HTTPS（本机地址 localhost / 127.0.0.1 可使用 HTTP）");
        } catch (BaseException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw invalid("请填写有效的 HTTPS 接口地址");
        }
    }

    private static boolean isLoopbackHost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        return "localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h) || "[::1]".equals(h);
    }

    private static void validateTokenLimits(int contextLimit, int maxOutputTokens) {
        if (contextLimit < MIN_CONTEXT_LIMIT || contextLimit > MAX_CONTEXT_LIMIT) {
            throw invalid("上下文上限需在 " + MIN_CONTEXT_LIMIT + " 至 " + MAX_CONTEXT_LIMIT + " 之间");
        }
        if (maxOutputTokens < MIN_OUTPUT_TOKENS || maxOutputTokens >= contextLimit) {
            throw invalid("最大输出 Token 需大于等于 " + MIN_OUTPUT_TOKENS + " 且小于上下文上限");
        }
    }

    private static String generateCode(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        String text = node.asText("").strip();
        return text.isEmpty() ? null : text;
    }

    private static String truncate(String text, int max) {
        if (text == null) return null;
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static BaseException invalid(String message) {
        return new BaseException(ErrorCode.INVALID_ARGUMENT, message);
    }
}
