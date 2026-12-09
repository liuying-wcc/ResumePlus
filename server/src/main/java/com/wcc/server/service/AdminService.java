package com.wcc.server.service;

import com.wcc.pojo.dto.AdminDTO;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.vo.AdminVO;
import com.wcc.pojo.vo.DashboardVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.SysUserVO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;

import java.util.List;

/**
 * 管理后台服务
 */
public interface AdminService {

    /** 仪表盘统计 */
    DashboardVO getDashboard();

    /** 用户列表（分页 + 用户名搜索） */
    PageResult<SysUserVO> listUsers(String username, Integer userType, Integer status, int page, int size);

    /** 冻结/解冻用户 */
    void updateUserStatus(Long id, Integer status);

    /** 全站职位列表（分页 + 关键词搜索） */
    PageResult<JobListVO> listAllJobs(String keyword, Integer status, Integer jobType, int page, int size);

    /** 强制下架/恢复职位 */
    void updateJobStatus(Long id, Integer status);

    // ==================== 模板管理 ====================

    List<TemplateVO> listTemplates();

    TemplateDetailVO getTemplate(Long id);

    Long createTemplate(Long adminId, TemplateDTO dto);

    void updateTemplate(Long id, Long adminId, TemplateDTO dto);

    void deleteTemplate(Long id);

    // ==================== 管理员管理（仅超级） ====================

    /** 管理员列表（含职能） */
    List<AdminVO> listAdmins();

    /** 创建子管理员（超级） */
    void createAdmin(AdminDTO dto);

    /** 更新子管理员（职能/显示名/重置密码，超级） */
    void updateAdmin(Long id, AdminDTO dto);

    /** 删除子管理员（超级，不能删自己） */
    void deleteAdmin(Long id);
}
