package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.ProfileItemReorderDTO;
import com.wcc.pojo.dto.ProfileItemSaveDTO;
import com.wcc.pojo.entity.ProfileItem;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.pojo.vo.ProfileItemListVO;
import com.wcc.pojo.vo.ProfileItemSummaryVO;
import com.wcc.pojo.vo.ProfileItemVO;
import com.wcc.server.repository.ProfileItemRepository;
import com.wcc.server.service.ProfileItemService;
import com.wcc.server.service.ProfileItemValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileItemServiceImpl implements ProfileItemService {

    private static final String SOURCE_MANUAL = "manual";

    private final ProfileItemRepository repository;
    private final ProfileItemValidator validator;

    @Override
    public ProfileItemSummaryVO summary(Long userId) {
        List<ProfileItem> rows = repository.lambdaQuery()
                .select(ProfileItem::getItemType)
                .eq(ProfileItem::getUserId, userId)
                .list();

        Map<String, Long> counts = new LinkedHashMap<>();
        for (ProfileCategoryEnum category : ProfileCategoryEnum.values()) {
            counts.put(category.getKey(), 0L);
        }
        for (ProfileItem row : rows) {
            counts.computeIfPresent(row.getItemType(), (k, v) -> v + 1L);
        }
        return ProfileItemSummaryVO.builder()
                .total(rows.size())
                .counts(counts)
                .build();
    }

    @Override
    public ProfileItemListVO list(Long userId, String category) {
        var query = repository.lambdaQuery().eq(ProfileItem::getUserId, userId);
        if (StringUtils.hasText(category)) {
            ProfileCategoryEnum resolved = validator.requireCategory(category);
            query.eq(ProfileItem::getItemType, resolved.getKey());
        }
        List<ProfileItemVO> items = query
                .orderByAsc(ProfileItem::getItemType)
                .orderByAsc(ProfileItem::getSortOrder)
                .orderByAsc(ProfileItem::getId)
                .list()
                .stream()
                .map(this::toVO)
                .toList();
        return ProfileItemListVO.builder().items(items).build();
    }

    @Override
    @Transactional
    public ProfileItemVO create(Long userId, ProfileItemSaveDTO dto) {
        if (dto == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请求参数不能为空");
        }
        ProfileCategoryEnum category = validator.requireCategory(dto.getCategory());
        Map<String, Object> cleaned = validator.validateAndClean(category, dto.getData());
        LocalDateTime now = LocalDateTime.now();

        // 个人信息（info）为单例，自动幂等 Upsert，避免并发或重复点击产生多条记录
        if (category.isSingleton()) {
            ProfileItem existing = repository.lambdaQuery()
                    .eq(ProfileItem::getUserId, userId)
                    .eq(ProfileItem::getItemType, category.getKey())
                    .orderByAsc(ProfileItem::getId)
                    .last("LIMIT 1 FOR UPDATE")
                    .one();
            if (existing != null) {
                existing.setItemData(cleaned);
                existing.setUpdatedAt(now);
                repository.updateById(existing);
                log.info("更新单例基础简历素材: userId={}, id={}, category={}", userId, existing.getId(), category.getKey());
                return toVO(existing);
            }
        }

        int nextOrder = nextSortOrder(userId, category.getKey());
        ProfileItem entity = ProfileItem.builder()
                .userId(userId)
                .itemType(category.getKey())
                .itemData(cleaned)
                .sourceType(SOURCE_MANUAL)
                .sourceDetail(null)
                .sortOrder(category.isSingleton() ? 0 : nextOrder)
                .createdAt(now)
                .updatedAt(now)
                .build();
        repository.save(entity);
        log.info("新增基础简历素材: userId={}, id={}, category={}", userId, entity.getId(), category.getKey());
        return toVO(entity);
    }

    @Override
    @Transactional
    public ProfileItemVO update(Long userId, Long id, ProfileItemSaveDTO dto) {
        if (dto == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请求参数不能为空");
        }
        ProfileItem existing = getOwnedOrThrow(userId, id);
        ProfileCategoryEnum targetCategory = validator.requireCategory(
                StringUtils.hasText(dto.getCategory()) ? dto.getCategory() : existing.getItemType()
        );
        if (!existing.getItemType().equals(targetCategory.getKey())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持修改素材所属分类");
        }
        Map<String, Object> cleaned = validator.validateAndClean(targetCategory, dto.getData());
        existing.setItemData(cleaned);
        existing.setUpdatedAt(LocalDateTime.now());
        repository.updateById(existing);
        log.info("更新基础简历素材: userId={}, id={}, category={}", userId, id, existing.getItemType());
        return toVO(existing);
    }

    @Override
    @Transactional
    public void delete(Long userId, Long id) {
        ProfileItem existing = getOwnedOrThrow(userId, id);
        repository.removeById(existing.getId());
        log.info("删除基础简历素材: userId={}, id={}, category={}", userId, id, existing.getItemType());
    }

    @Override
    @Transactional
    public void reorder(Long userId, ProfileItemReorderDTO dto) {
        if (dto == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "排序参数不能为空");
        }
        ProfileCategoryEnum category = validator.requireCategory(dto.getCategory());
        if (category.isSingleton()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "该分类不支持排序");
        }
        List<Long> ids = dto.getIds();
        if (ids == null || ids.isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "排序列表不能为空");
        }

        List<ProfileItem> rows = repository.lambdaQuery()
                .eq(ProfileItem::getUserId, userId)
                .eq(ProfileItem::getItemType, category.getKey())
                .last("FOR UPDATE")
                .list();
        Set<Long> expected = rows.stream().map(ProfileItem::getId).collect(Collectors.toSet());
        if (ids.size() != expected.size()
                || new HashSet<>(ids).size() != ids.size()
                || !expected.equals(new HashSet<>(ids))) {
            throw new BaseException(ErrorCode.CONFLICT, "素材列表已变化，请刷新后重试");
        }

        Map<Long, ProfileItem> byId = new HashMap<>(rows.size());
        rows.forEach(row -> byId.put(row.getId(), row));
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < ids.size(); i++) {
            ProfileItem item = byId.get(ids.get(i));
            item.setSortOrder((i + 1) * 10);
            item.setUpdatedAt(now);
            repository.updateById(item);
        }
        log.info("重排基础简历素材: userId={}, category={}, count={}", userId, category.getKey(), ids.size());
    }

    private ProfileItem getOwnedOrThrow(Long userId, Long id) {
        if (id == null || id <= 0) {
            throw new BaseException(ErrorCode.NOT_FOUND, "素材不存在");
        }
        ProfileItem item = repository.getById(id);
        if (item == null || !Objects.equals(item.getUserId(), userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "素材不存在");
        }
        return item;
    }

    private int nextSortOrder(Long userId, String itemType) {
        ProfileItem last = repository.lambdaQuery()
                .select(ProfileItem::getSortOrder)
                .eq(ProfileItem::getUserId, userId)
                .eq(ProfileItem::getItemType, itemType)
                .orderByDesc(ProfileItem::getSortOrder)
                .orderByDesc(ProfileItem::getId)
                .last("LIMIT 1")
                .one();
        int currentMax = (last == null || last.getSortOrder() == null) ? 0 : last.getSortOrder();
        return currentMax + 10;
    }

    private ProfileItemVO toVO(ProfileItem item) {
        return ProfileItemVO.builder()
                .id(item.getId())
                .category(item.getItemType())
                .data(item.getItemData() == null ? Map.of() : item.getItemData())
                .sortOrder(item.getSortOrder())
                .sourceType(item.getSourceType())
                .updatedAt(item.getUpdatedAt())
                .build();
    }
}
