package com.wcc.server.service;

import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.ResumeListVO;

public interface ResumeService {

    /**
     * 新建简历（仅创建主记录，内容模块在首次保存时创建）
     *
     * @return 新简历 ID
     */
    Long createResume(Long userId, ResumeCreateDTO dto);

    /**
     * 当前用户的简历列表（分页）
     */
    PageResult<ResumeListVO> listResumes(Long userId, int page, int size);

    /**
     * 简历详情（含已保存的内容模块）
     */
    ResumeDetailVO getResumeDetail(Long id, Long userId);

    /**
     * 更新简历元信息（title / templateId / targetJob / industry / language）
     */
    void updateResume(Long id, Long userId, ResumeUpdateDTO dto);

    /**
     * 删除简历（逻辑删除，同时软删内容模块）
     */
    void deleteResume(Long id, Long userId);

    /**
     * 复制简历（深拷贝：简历 + 全部内容模块，标题加"（副本）"）
     *
     * @return 新简历 ID
     */
    Long duplicateResume(Long id, Long userId);

    /**
     * 置顶/取消置顶简历（置顶需 VIP 权益 isTopResume，否则抛 4001）
     */
    void setTopResume(Long id, Long userId, Boolean isTop);
}
