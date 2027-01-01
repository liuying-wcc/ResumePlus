package com.wcc.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.AiModel;
import com.wcc.pojo.entity.AiProvider;
import com.wcc.pojo.vo.AiUsageSummaryVO;
import com.wcc.pojo.vo.AiUsageSummaryVO.CostLineVO;
import com.wcc.pojo.vo.AiUsageSummaryVO.ModelOptionVO;
import com.wcc.pojo.vo.AiUsageSummaryVO.ModelUsageVO;
import com.wcc.server.mapper.AiModelMapper;
import com.wcc.server.mapper.AiProviderMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 个人设置 · AI 用量与费用汇总服务。
 * 唯一统计来源为 ai_model_call INNER JOIN ai_run（排除在途 RUNNING，绝不查/累加 ai_message）。
 * Python 写入的 started_at 为 UTC 无时区时间，本服务按北京时间自然日换算为 UTC 左闭右开区间查询。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiUsageService {

    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private static final long MAX_CUSTOM_SPAN_DAYS = 366;

    private final JdbcTemplate jdbcTemplate;
    private final AiProviderMapper providerMapper;
    private final AiModelMapper modelMapper;

    private record DateWindow(String range, LocalDate start, LocalDate end,
                              LocalDateTime utcStart, LocalDateTime utcEndExclusive) {}

    private record CurrencySourceKey(String currency, String costSource) {}

    private static final class CostBucket {
        BigDecimal amount = BigDecimal.ZERO;
        long calls = 0;

        void add(BigDecimal value, long callCount) {
            if (value != null) {
                amount = amount.add(value);
            }
            calls += callCount;
        }
    }

    private static final class ModelAccumulator {
        final String modelCode;
        final String modelName;
        final String providerCode;
        long calls = 0;
        long inputTokens = 0;
        long cacheReadTokens = 0;
        long outputTokens = 0;
        long actualCalls = 0;
        long estimatedCalls = 0;
        long unknownCostCalls = 0;
        final Map<CurrencySourceKey, CostBucket> costs = new LinkedHashMap<>();

        ModelAccumulator(String modelCode, String modelName, String providerCode) {
            this.modelCode = modelCode;
            this.modelName = modelName;
            this.providerCode = providerCode;
        }
    }

    public AiUsageSummaryVO summarize(long userId, String rawRange, String rawStartDate,
                                      String rawEndDate, String rawModelCode) {
        DateWindow window = resolveWindow(rawRange, rawStartDate, rawEndDate);
        String modelFilter = (rawModelCode == null || rawModelCode.isBlank()) ? null : rawModelCode.strip();
        if (modelFilter != null && modelFilter.length() > 128) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模型筛选参数无效");
        }

        boolean hasAnyHistory = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM ai_model_call c INNER JOIN ai_run r ON r.id = c.run_id "
                        + "WHERE r.user_id = ? AND c.status <> 'RUNNING')",
                Boolean.class, userId));

        Map<String, AiModel> configuredByCode = loadConfiguredModels(userId);
        Map<Long, String> providerCodeById = providerMapper.selectList(
                        new LambdaQueryWrapper<AiProvider>().eq(AiProvider::getUserId, userId))
                .stream()
                .collect(Collectors.toMap(AiProvider::getId, AiProvider::getProviderCode, (a, b) -> a));

        List<ModelOptionVO> modelOptions = buildModelOptions(userId, configuredByCode, providerCodeById);

        StringBuilder sql = new StringBuilder("""
                SELECT
                    COALESCE(NULLIF(c.model_code, ''), c.model, 'UNKNOWN') AS model_key,
                    MAX(c.model) AS raw_model,
                    MAX(COALESCE(c.provider, '')) AS provider_code,
                    UPPER(COALESCE(NULLIF(c.currency, ''), '')) AS currency_code,
                    CASE
                        WHEN c.actual_cost IS NOT NULL AND NULLIF(c.currency, '') IS NOT NULL THEN 'ACTUAL'
                        WHEN c.estimated_cost IS NOT NULL AND NULLIF(c.currency, '') IS NOT NULL THEN 'ESTIMATED'
                        ELSE 'UNKNOWN'
                    END AS cost_source,
                    COUNT(*) AS call_count,
                    COALESCE(SUM(COALESCE(c.input_tokens, 0)), 0) AS input_tokens,
                    COALESCE(SUM(COALESCE(c.cache_read_tokens, 0)), 0) AS cache_read_tokens,
                    COALESCE(SUM(COALESCE(c.output_tokens, 0)), 0) AS output_tokens,
                    COALESCE(SUM(CASE
                        WHEN c.actual_cost IS NOT NULL AND NULLIF(c.currency, '') IS NOT NULL THEN c.actual_cost
                        WHEN c.estimated_cost IS NOT NULL AND NULLIF(c.currency, '') IS NOT NULL THEN c.estimated_cost
                        ELSE 0
                    END), 0) AS cost_sum
                FROM ai_model_call c
                INNER JOIN ai_run r ON r.id = c.run_id
                WHERE r.user_id = ?
                  AND c.status <> 'RUNNING'
                  AND c.started_at >= ?
                  AND c.started_at < ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(Timestamp.valueOf(window.utcStart()));
        args.add(Timestamp.valueOf(window.utcEndExclusive()));
        if (modelFilter != null) {
            sql.append(" AND COALESCE(NULLIF(c.model_code, ''), c.model, 'UNKNOWN') = ? ");
            args.add(modelFilter);
        }
        sql.append(" GROUP BY model_key, currency_code, cost_source");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());

        long totalCalls = 0;
        long totalInput = 0;
        long totalCacheRead = 0;
        long totalOutput = 0;
        long totalUnknownCalls = 0;
        Map<CurrencySourceKey, CostBucket> globalCosts = new LinkedHashMap<>();
        Map<String, ModelAccumulator> perModel = new LinkedHashMap<>();

        for (Map<String, Object> row : rows) {
            String modelKey = String.valueOf(row.get("model_key"));
            String rawModel = Objects.toString(row.get("raw_model"), modelKey);
            String providerCode = Objects.toString(row.get("provider_code"), "");
            String currency = Objects.toString(row.get("currency_code"), "");
            String costSource = Objects.toString(row.get("cost_source"), "UNKNOWN");
            long calls = toLong(row.get("call_count"));
            long input = toLong(row.get("input_tokens"));
            long cacheRead = toLong(row.get("cache_read_tokens"));
            long output = toLong(row.get("output_tokens"));
            BigDecimal costSum = toDecimal(row.get("cost_sum"));

            totalCalls += calls;
            totalInput += input;
            totalCacheRead += cacheRead;
            totalOutput += output;

            AiModel configured = configuredByCode.get(modelKey);
            String displayName = configured != null
                    ? configured.getModelName()
                    : (rawModel == null || rawModel.isBlank() ? modelKey : rawModel);
            String resolvedProvider = providerCode.isBlank() && configured != null
                    ? providerCodeById.getOrDefault(configured.getProviderId(), "")
                    : providerCode;

            ModelAccumulator acc = perModel.computeIfAbsent(
                    modelKey, k -> new ModelAccumulator(k, displayName, resolvedProvider));
            acc.calls += calls;
            acc.inputTokens += input;
            acc.cacheReadTokens += cacheRead;
            acc.outputTokens += output;

            if ("ACTUAL".equals(costSource) || "ESTIMATED".equals(costSource)) {
                CurrencySourceKey key = new CurrencySourceKey(currency, costSource);
                globalCosts.computeIfAbsent(key, ignored -> new CostBucket()).add(costSum, calls);
                acc.costs.computeIfAbsent(key, ignored -> new CostBucket()).add(costSum, calls);
                if ("ACTUAL".equals(costSource)) {
                    acc.actualCalls += calls;
                } else {
                    acc.estimatedCalls += calls;
                }
            } else {
                totalUnknownCalls += calls;
                acc.unknownCostCalls += calls;
            }
        }

        List<CostLineVO> costTotals = toSortedCostLines(globalCosts);
        List<ModelUsageVO> byModel = perModel.values().stream()
                .sorted(Comparator.comparingLong((ModelAccumulator a) -> a.calls).reversed()
                        .thenComparing(Comparator.comparingLong((ModelAccumulator a) -> a.inputTokens + a.outputTokens).reversed())
                        .thenComparing(a -> a.modelName))
                .map(acc -> new ModelUsageVO(
                        acc.modelCode,
                        acc.modelName,
                        acc.providerCode,
                        acc.calls,
                        acc.inputTokens,
                        acc.cacheReadTokens,
                        acc.outputTokens,
                        toSortedCostLines(acc.costs),
                        acc.unknownCostCalls,
                        resolveBillingStatus(acc.actualCalls, acc.estimatedCalls, acc.unknownCostCalls)
                ))
                .toList();

        return new AiUsageSummaryVO(
                window.range(),
                window.start().toString(),
                window.end().toString(),
                modelFilter,
                hasAnyHistory,
                totalCalls,
                totalInput,
                totalCacheRead,
                totalOutput,
                totalUnknownCalls,
                costTotals,
                byModel,
                modelOptions
        );
    }

    private Map<String, AiModel> loadConfiguredModels(long userId) {
        List<AiModel> models = modelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getUserId, userId)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId));
        Map<String, AiModel> map = new LinkedHashMap<>();
        for (AiModel m : models) {
            map.put(m.getModelCode(), m);
        }
        return map;
    }

    private List<ModelOptionVO> buildModelOptions(long userId,
                                                  Map<String, AiModel> configuredByCode,
                                                  Map<Long, String> providerCodeById) {
        Map<String, ModelOptionVO> options = new LinkedHashMap<>();
        for (AiModel m : configuredByCode.values()) {
            options.put(m.getModelCode(), new ModelOptionVO(
                    m.getModelCode(),
                    m.getModelName(),
                    providerCodeById.getOrDefault(m.getProviderId(), ""),
                    true
            ));
        }
        List<Map<String, Object>> historyRows = jdbcTemplate.queryForList("""
                SELECT
                    COALESCE(NULLIF(c.model_code, ''), c.model, 'UNKNOWN') AS model_key,
                    MAX(c.model) AS raw_model,
                    MAX(COALESCE(c.provider, '')) AS provider_code
                FROM ai_model_call c
                INNER JOIN ai_run r ON r.id = c.run_id
                WHERE r.user_id = ?
                  AND c.status <> 'RUNNING'
                GROUP BY model_key
                ORDER BY MAX(c.started_at) DESC
                """, userId);
        for (Map<String, Object> row : historyRows) {
            String key = String.valueOf(row.get("model_key"));
            if (options.containsKey(key)) continue;
            String rawModel = Objects.toString(row.get("raw_model"), key);
            String providerCode = Objects.toString(row.get("provider_code"), "");
            options.put(key, new ModelOptionVO(
                    key,
                    rawModel == null || rawModel.isBlank() ? key : rawModel,
                    providerCode,
                    false
            ));
        }
        return new ArrayList<>(options.values());
    }

    private static DateWindow resolveWindow(String rawRange, String rawStart, String rawEnd) {
        String range = (rawRange == null || rawRange.isBlank()) ? "7d" : rawRange.strip().toLowerCase();
        LocalDate today = LocalDate.now(BEIJING);
        LocalDate start;
        LocalDate end;
        switch (range) {
            case "7d" -> {
                end = today;
                start = today.minusDays(6);
            }
            case "30d" -> {
                end = today;
                start = today.minusDays(29);
            }
            case "custom" -> {
                start = parseDate(rawStart, "开始日期");
                end = parseDate(rawEnd, "结束日期");
                if (start.isAfter(end)) {
                    throw new BaseException(ErrorCode.INVALID_ARGUMENT, "开始日期不能晚于结束日期");
                }
                if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_CUSTOM_SPAN_DAYS) {
                    throw new BaseException(ErrorCode.INVALID_ARGUMENT, "自定义查询区间最长不超过 366 天");
                }
            }
            default -> throw new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的时间范围：" + range);
        }
        LocalDateTime utcStart = start.atStartOfDay(BEIJING).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime utcEndExclusive = end.plusDays(1).atStartOfDay(BEIJING).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        return new DateWindow(range, start, end, utcStart, utcEndExclusive);
    }

    private static LocalDate parseDate(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择" + label);
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, label + "格式无效，请使用 YYYY-MM-DD");
        }
    }

    private static List<CostLineVO> toSortedCostLines(Map<CurrencySourceKey, CostBucket> map) {
        return map.entrySet().stream()
                .sorted(Comparator
                        .comparingInt((Map.Entry<CurrencySourceKey, CostBucket> e) -> currencyRank(e.getKey().currency()))
                        .thenComparing(e -> e.getKey().currency())
                        .thenComparingInt(e -> "ACTUAL".equals(e.getKey().costSource()) ? 0 : 1))
                .map(e -> new CostLineVO(
                        e.getKey().currency(),
                        e.getKey().costSource(),
                        formatDecimal(e.getValue().amount),
                        e.getValue().calls
                ))
                .toList();
    }

    private static int currencyRank(String currency) {
        return switch (currency) {
            case "CNY" -> 0;
            case "USD" -> 1;
            default -> 2;
        };
    }

    private static String resolveBillingStatus(long actualCalls, long estimatedCalls, long unknownCalls) {
        long priced = actualCalls + estimatedCalls;
        if (priced == 0) return "UNKNOWN";
        if (unknownCalls > 0) return "PARTIAL_UNKNOWN";
        if (actualCalls > 0 && estimatedCalls > 0) return "MIXED";
        return actualCalls > 0 ? "ACTUAL" : "ESTIMATED";
    }

    private static String formatDecimal(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private static long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }

    private static BigDecimal toDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        return new BigDecimal(val.toString());
    }
}
