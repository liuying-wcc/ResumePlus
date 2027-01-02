package com.wcc.server.service;

import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.ResumeListVO;
import com.wcc.pojo.vo.VersionVO;

public interface ResumeService {

    /**
     * 幂等新建正式简历并初始化路线 B 九大标准模块（自动一次性带入基础简历个人信息）。
     *
     * @return 新简历 ID
     */
    Long createResume(Long userId, ResumeCreateDTO dto, Long queryJobId, String idempotencyKey);

    /**
     * 当前用户的简历列表（分页；ignoreTop=true 时忽略置顶，按更新时间倒序，供首页使用）
     */
    PageResult<ResumeListVO> listResumes(Long userId, int page, int size, Long jobId, boolean ignoreTop);

    /**
     * 简历详情（含按 sortOrder, id 升序排列的内容模块）
     */
    ResumeDetailVO getResumeDetail(Long id, Long userId);

    /**
     * 更新简历元信息（title / templateId / targetJob / industry / language），校验 resume.version 乐观锁。
     */
    VersionVO updateResume(Long id, Long userId, ResumeUpdateDTO dto);

    /**
     * 删除简历（逻辑删除，同时软删内容模块与 AI 会话关联）
     */
    void deleteResume(Long id, Long userId);

    /**
     * 幂等复制正式简历（简历库复制 targetJobId=null 生成未关联副本；岗位库复制绑定至指定在用岗位）。
     *
     * @return 新简历 ID
     */
    Long duplicateResume(Long sourceId, Long userId, Long targetJobId, String idempotencyKey);

    /**
     * 置顶/取消置顶简历（仅更新 is_top，不刷新 update_time）
     */
    void setTopResume(Long id, Long userId, Boolean isTop);
}
