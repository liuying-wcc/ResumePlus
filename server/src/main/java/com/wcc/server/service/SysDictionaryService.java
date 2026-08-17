package com.wcc.server.service;

import com.wcc.pojo.dto.DictDTO;
import com.wcc.pojo.entity.SysDictionary;
import com.wcc.pojo.vo.DictItemVO;

import java.util.List;
import java.util.Map;

public interface SysDictionaryService {

    /**
     * 全部启用的字典，按 type 分组（前端拉一次缓存，渲染所有下拉）
     */
    Map<String, List<DictItemVO>> getAllDicts();

    /**
     * 全部字典项（管理后台，含停用，按 type + sort 排序）
     */
    List<SysDictionary> listAll();

    /**
     * 新增字典项
     */
    void create(DictDTO dto, Long userId);

    /**
     * 更新字典项
     */
    void update(Long id, DictDTO dto, Long userId);

    /**
     * 删除字典项（物理删除，字典无引用）
     */
    void delete(Long id);
}
