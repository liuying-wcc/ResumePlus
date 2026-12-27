package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.DictDTO;
import com.wcc.pojo.entity.SysDictionary;
import com.wcc.pojo.vo.DictItemVO;
import com.wcc.server.repository.SysDictionaryRepository;
import com.wcc.server.service.SysDictionaryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SysDictionaryServiceImpl implements SysDictionaryService {

    private static final List<String> RETIRED = List.of("company_scale", "company_type");
    private final SysDictionaryRepository dictRepository;

    @Override
    public Map<String, List<DictItemVO>> getAllDicts() {
        List<SysDictionary> list = dictRepository.lambdaQuery()
                .notIn(SysDictionary::getType, RETIRED)
                .eq(SysDictionary::getIsActive, (byte) 1)
                .orderByAsc(SysDictionary::getType)
                .orderByAsc(SysDictionary::getSort)
                .list();
        // 按 type 分组，保留插入顺序
        return list.stream().collect(Collectors.groupingBy(
                SysDictionary::getType,
                LinkedHashMap::new,
                Collectors.mapping(d -> DictItemVO.builder().code(d.getCode()).label(d.getLabel()).build(),
                        Collectors.toList())));
    }

    @Override
    public List<SysDictionary> listAll() {
        return dictRepository.lambdaQuery()
                .notIn(SysDictionary::getType, RETIRED)
                .orderByAsc(SysDictionary::getType)
                .orderByAsc(SysDictionary::getSort)
                .list();
    }

    @Override
    public void create(DictDTO dto, Long userId) {
        validate(dto);
        Long exist = dictRepository.lambdaQuery()
                .notIn(SysDictionary::getType, RETIRED)
                .eq(SysDictionary::getType, dto.getType())
                .eq(SysDictionary::getCode, dto.getCode())
                .count();
        if (exist != null && exist > 0) {
            throw new BaseException(ErrorCode.DUPLICATE_NAME, "该类型下已存在相同键值");
        }
        LocalDateTime now = LocalDateTime.now();
        dictRepository.save(SysDictionary.builder()
                .type(dto.getType())
                .typeName(dto.getTypeName())
                .code(dto.getCode())
                .label(dto.getLabel())
                .sort(dto.getSort() == null ? 0 : dto.getSort())
                .isActive(dto.getIsActive() == null ? (byte) 1 : dto.getIsActive().byteValue())
                .createTime(now)
                .updateTime(now)
                .isDeleted((byte) 0)
                .build());
        log.info("新增字典项: type={}, code={}", dto.getType(), dto.getCode());
    }

    @Override
    public void update(Long id, DictDTO dto, Long userId) {
        SysDictionary dict = dictRepository.getById(id);
        if (dict == null || RETIRED.contains(dict.getType())) {
            throw new BaseException(ErrorCode.NOT_FOUND, "字典项不存在");
        }
        validate(dto);
        if (dto.getLabel() != null) dict.setLabel(dto.getLabel());
        if (dto.getTypeName() != null) dict.setTypeName(dto.getTypeName());
        if (dto.getSort() != null) dict.setSort(dto.getSort());
        if (dto.getIsActive() != null) dict.setIsActive(dto.getIsActive().byteValue());
        dict.setUpdateTime(LocalDateTime.now());
        dictRepository.updateById(dict);
        log.info("更新字典项: id={}", id);
    }

    @Override
    public void delete(Long id) {
        var row = dictRepository.getById(id);
        if (row == null || RETIRED.contains(row.getType())) throw new BaseException(ErrorCode.NOT_FOUND);
        dictRepository.removeById(id);
        log.info("删除字典项: id={}", id);
    }

    private void validate(DictDTO dto) {
        if (dto.getType() == null || dto.getType().isBlank() || RETIRED.contains(dto.getType())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "字典类型不能为空");
        }
        if (!StringUtils.hasText(dto.getCode())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "字典键不能为空");
        }
        if (!StringUtils.hasText(dto.getLabel())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "字典值不能为空");
        }
    }
}
