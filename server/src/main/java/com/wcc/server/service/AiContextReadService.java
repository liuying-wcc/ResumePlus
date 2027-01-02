package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiJobContextDTO;
import com.wcc.pojo.entity.ProfileItem;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.server.repository.ProfileItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * AI 链路专用只读脱敏上下文聚合服务（隐私隔离单一审计入口）：
 * 1) 读取岗位 JD 时 SQL 层面物理不查 notes；
 * 2) 读取基础简历素材时硬拦截 info 分类、剥离 source_detail，且全部字段经 ResumePrivacy 脱敏；
 * 3) 对话工具读取素材前强校验 ai_run.run_config.allowReadProfile == true，否则 403。
 */
@Service
@RequiredArgsConstructor
public class AiContextReadService {

    private static final List<ProfileCategoryEnum> READABLE_PROFILE_CATEGORIES = Arrays.stream(ProfileCategoryEnum.values())
            .filter(c -> c != ProfileCategoryEnum.INFO)
            .toList();

    private final JdbcTemplate db;
    private final ResumeReadService reads;
    private final ProfileItemRepository profileItemRepository;
    private final ObjectMapper json;

    /**
     * 读取目标岗位脱敏上下文（严禁查询 user_job.notes）。
     *
     * @param requireActive true（分步推荐）时未关联/不存在/已归档直接抛错；false（自由对话）时返回 Optional.empty() 走无岗位兜底
     */
    public Optional<AiJobContextDTO> readJobContext(Long userId, Long jobId, boolean requireActive) {
        if (jobId == null) {
            if (requireActive) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请先为简历关联目标岗位后再使用 AI 分步推荐");
            }
            return Optional.empty();
        }
        List<Map<String, Object>> rows = db.queryForList("""
                SELECT id, company, title, department, city, salary, description, archived
                FROM user_job
                WHERE user_id = ? AND id = ?
                """, userId, jobId);
        if (rows.isEmpty()) {
            if (requireActive) {
                throw new BaseException(ErrorCode.NOT_FOUND, "关联的目标岗位不存在");
            }
            return Optional.empty();
        }
        Map<String, Object> row = rows.get(0);
        boolean archived = row.get("archived") instanceof Number n && n.intValue() != 0;
        if (archived) {
            if (requireActive) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "关联的目标岗位已归档，请先恢复或切换在用岗位");
            }
            return Optional.empty();
        }
        return Optional.of(new AiJobContextDTO(
                ((Number) row.get("id")).longValue(),
                str(row.get("company")),
                str(row.get("title")),
                str(row.get("department")),
                str(row.get("city")),
                str(row.get("salary")),
                str(row.get("description"))
        ));
    }

    /**
     * 只读读取基础简历 8 类内容素材（硬拦截 info，输出严格剥离 sourceType 与 sourceDetail）。
     */
    public Map<String, List<Map<String, Object>>> readMaskedProfileItems(
            Long userId, Collection<ProfileCategoryEnum> requested) {
        Set<ProfileCategoryEnum> categories = new LinkedHashSet<>();
        if (requested == null || requested.isEmpty()) {
            categories.addAll(READABLE_PROFILE_CATEGORIES);
        } else {
            for (ProfileCategoryEnum c : requested) {
                if (c != null && c != ProfileCategoryEnum.INFO) {
                    categories.add(c);
                }
            }
        }
        if (categories.isEmpty()) {
            return Map.of();
        }
        List<String> keys = categories.stream().map(ProfileCategoryEnum::getKey).toList();
        List<ProfileItem> rows = profileItemRepository.lambdaQuery()
                .eq(ProfileItem::getUserId, userId)
                .in(ProfileItem::getItemType, keys)
                .orderByAsc(ProfileItem::getSortOrder)
                .orderByAsc(ProfileItem::getId)
                .list();

        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (ProfileCategoryEnum c : categories) {
            grouped.put(c.getKey(), new ArrayList<>());
        }
        for (ProfileItem row : rows) {
            Optional<ProfileCategoryEnum> catOpt = ProfileCategoryEnum.fromKey(row.getItemType());
            if (catOpt.isEmpty() || catOpt.get() == ProfileCategoryEnum.INFO) {
                continue;
            }
            ProfileCategoryEnum cat = catOpt.get();
            ModuleTypeEnum moduleType = ResumeReadService.resolveModuleType(cat.getModuleTypeCode());
            JsonNode rawNode = json.valueToTree(row.getItemData() == null ? Map.of() : row.getItemData());
            Map<String, Object> cleaned = ResumeReadService.cleanProfileItem(moduleType, rawNode);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", row.getId().toString());
            entry.put("data", cleaned);
            grouped.computeIfAbsent(cat.getKey(), ignored -> new ArrayList<>()).add(entry);
        }
        return grouped;
    }

    /**
     * 供内部工具 /internal/ai/tools/read-profile-items 调用：
     * 强校验活动 ai_run 归属 + 二次查库核验 run_config.allowReadProfile == true（未开启直接 403）。
     */
    public Map<String, Object> readProfileItemsForRun(ResumeReadService.Query query, List<String> categoryKeys) {
        reads.active(query);
        if (!isAllowReadProfileEnabled(query)) {
            throw new BaseException(ErrorCode.FORBIDDEN, "当前对话未授权读取基础简历素材库");
        }
        List<ProfileCategoryEnum> resolved = resolveRequestedCategories(categoryKeys);
        return Map.of("items", readMaskedProfileItems(query.userId(), resolved));
    }

    private boolean isAllowReadProfileEnabled(ResumeReadService.Query query) {
        List<String> configs = db.queryForList("""
                SELECT run_config FROM ai_run
                WHERE request_id = ? AND user_id = ?
                  AND active_user_id IS NOT NULL AND active_until > UTC_TIMESTAMP(6)
                """, String.class, query.requestId(), query.userId());
        if (configs.isEmpty() || configs.get(0) == null || configs.get(0).isBlank()) {
            return false;
        }
        try {
            JsonNode node = json.readTree(configs.get(0));
            return node.path("allowReadProfile").asBoolean(false);
        } catch (Exception ex) {
            return false;
        }
    }

    private List<ProfileCategoryEnum> resolveRequestedCategories(List<String> categoryKeys) {
        if (categoryKeys == null || categoryKeys.isEmpty()) {
            return READABLE_PROFILE_CATEGORIES;
        }
        List<ProfileCategoryEnum> result = new ArrayList<>();
        for (String raw : categoryKeys) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            ProfileCategoryEnum cat = ProfileCategoryEnum.fromKey(raw.strip())
                    .orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的素材分类：" + raw));
            if (cat == ProfileCategoryEnum.INFO) {
                throw new BaseException(ErrorCode.FORBIDDEN, "基础简历个人信息不可通过素材接口读取");
            }
            result.add(cat);
        }
        return result.isEmpty() ? READABLE_PROFILE_CATEGORIES : result;
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value).strip();
    }
}
