package com.wcc.server.service;

import com.wcc.pojo.dto.ProfileItemReorderDTO;
import com.wcc.pojo.dto.ProfileItemSaveDTO;
import com.wcc.pojo.vo.ProfileItemListVO;
import com.wcc.pojo.vo.ProfileItemSummaryVO;
import com.wcc.pojo.vo.ProfileItemVO;

public interface ProfileItemService {

    /** 获取当前用户基础简历素材总数与各分类计数 */
    ProfileItemSummaryVO summary(Long userId);

    /** 获取当前用户基础简历素材列表（可选按分类筛选） */
    ProfileItemListVO list(Long userId, String category);

    /** 新增素材（info 单例分类自动幂等 Upsert） */
    ProfileItemVO create(Long userId, ProfileItemSaveDTO dto);

    /** 更新单条素材 */
    ProfileItemVO update(Long userId, Long id, ProfileItemSaveDTO dto);

    /** 删除单条素材（物理删除，不影响已保存正式简历） */
    void delete(Long userId, Long id);

    /** 同分类原子批量重排 */
    void reorder(Long userId, ProfileItemReorderDTO dto);
}
