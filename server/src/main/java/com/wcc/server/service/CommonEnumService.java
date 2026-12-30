package com.wcc.server.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.enums.DegreeEnum;
import com.wcc.pojo.enums.JobStatusEnum;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.pojo.enums.StudyTypeEnum;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 工作区按需枚举服务：以 Java 枚举类为唯一事实源，按类型独立缓存于 Redis（resumeplus:cache:enum:{type}）。
 */
@Service
@RequiredArgsConstructor
public class CommonEnumService {

    private static final TypeReference<List<Map<String, Object>>> ENUM_LIST_TYPE = new TypeReference<>() {};

    private static final Map<String, Supplier<List<Map<String, Object>>>> REGISTRY = Map.of(
            "job-status", CommonEnumService::jobStatusList,
            "profile-categories", CommonEnumService::profileCategoryList,
            "module-types", CommonEnumService::moduleTypeList,
            "degrees", CommonEnumService::degreeList,
            "study-types", CommonEnumService::studyTypeList
    );

    private final RedisUtils redisUtils;

    /** 按枚举类型按需查询并走防穿透/防击穿独立缓存。 */
    public List<Map<String, Object>> getByType(String type) {
        if (type == null || !REGISTRY.containsKey(type)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "不支持的枚举类型");
        }
        List<Map<String, Object>> list = redisUtils.getOrLoad(
                RedisKeys.cacheEnum(type),
                RedisKeys.cacheLock("enum-" + type),
                ENUM_LIST_TYPE,
                RedisPolicy.CACHE_ENUMS_TTL,
                REGISTRY.get(type)
        );
        return list == null ? List.of() : list;
    }

    private static List<Map<String, Object>> jobStatusList() {
        return Arrays.stream(JobStatusEnum.values())
                .map(item -> orderedMap("value", item.getValue(), "label", item.getLabel(), "tagType", item.getTagType()))
                .toList();
    }

    private static List<Map<String, Object>> profileCategoryList() {
        return Arrays.stream(ProfileCategoryEnum.values())
                .map(item -> orderedMap(
                        "key", item.getKey(),
                        "label", item.getLabel(),
                        "singleton", item.isSingleton(),
                        "addText", item.getAddText(),
                        "moduleTypeCode", item.getModuleTypeCode()))
                .toList();
    }

    private static List<Map<String, Object>> moduleTypeList() {
        return Arrays.stream(ModuleTypeEnum.values())
                .sorted(Comparator.comparingInt(ModuleTypeEnum::getDefaultSortOrder))
                .map(item -> orderedMap(
                        "code", item.getCode(),
                        "name", item.getName(),
                        "defaultSortOrder", item.getDefaultSortOrder()))
                .toList();
    }

    private static List<Map<String, Object>> degreeList() {
        return Arrays.stream(DegreeEnum.values())
                .map(item -> orderedMap("code", item.getCode(), "label", item.getLabel()))
                .toList();
    }

    private static List<Map<String, Object>> studyTypeList() {
        return Arrays.stream(StudyTypeEnum.values())
                .map(item -> orderedMap("code", item.getCode(), "label", item.getLabel()))
                .toList();
    }

    private static Map<String, Object> orderedMap(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>(pairs.length / 2);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }
}
