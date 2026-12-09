package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.AdminDTO;
import com.wcc.pojo.dto.CompanyReviewDTO;
import com.wcc.pojo.dto.DictDTO;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.SysDictionary;
import com.wcc.pojo.vo.AdminVO;
import com.wcc.pojo.vo.CompanyVO;
import com.wcc.pojo.vo.DashboardVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.SysUserVO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.annotation.AuditLog;
import com.wcc.server.annotation.RequireAdminType;
import com.wcc.server.service.AdminService;
import com.wcc.server.service.CompanyService;
import com.wcc.server.service.SysDictionaryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理后台接口（需 ROLE_ADMIN）
 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Slf4j
public class AdminController {

    private final AdminService adminService;
    private final CompanyService companyService;
    private final SysDictionaryService sysDictionaryService;

    /**
     * 仪表盘统计（所有管理员可见）
     */
    @GetMapping("/dashboard")
    @RequireAdminType({0, 1, 2, 3})
    public Result<DashboardVO> dashboard() {
        return Result.ok(adminService.getDashboard());
    }

    // ==================== 用户管理（超级 + 运营） ====================

    /**
     * 用户列表（分页 + 用户名搜索）
     */
    @GetMapping("/users")
    @RequireAdminType({0, 1})
    public Result<PageResult<SysUserVO>> listUsers(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer userType,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(adminService.listUsers(username, userType, status, page, size));
    }

    /**
     * 冻结/解冻用户（status 0/1）
     */
    @PutMapping("/users/{id}/status")
    @RequireAdminType({0, 1})
    @AuditLog("用户冻结/解冻")
    public Result<?> updateUserStatus(@PathVariable Long id, @RequestBody com.wcc.pojo.dto.UserStatusDTO dto) {
        adminService.updateUserStatus(id, dto.getStatus());
        log.info("管理员操作用户状态: userId={}, status={}", id, dto.getStatus());
        return Result.ok(null);
    }

    // ==================== 企业审核（超级 + 审核专员） ====================

    /**
     * 企业审核列表（默认待审核 status=1）
     */
    @GetMapping("/companies")
    @RequireAdminType({0, 2})
    public Result<PageResult<CompanyVO>> listCompanies(
            @RequestParam(defaultValue = "1") Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) String companyScale,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(companyService.listCompanies(status == -1 ? null : status, keyword, industry, companyScale, page, size));
    }

    /**
     * 企业审核：通过（status=2）/ 驳回（status=3 + rejectReason 必填）
     */
    @PutMapping("/companies/{id}/auth")
    @RequireAdminType({0, 2})
    @AuditLog("企业审核")
    public Result<?> reviewCompany(@PathVariable Long id, @RequestBody CompanyReviewDTO dto) {
        companyService.reviewCompany(id, dto.getStatus(), dto.getRejectReason());
        log.info("企业审核: companyId={}, result={}", id, dto.getStatus() == 2 ? "通过" : "驳回");
        return Result.ok(null);
    }

    // ==================== 职位管理（超级 + 审核专员） ====================

    /**
     * 全站职位列表
     */
    @GetMapping("/jobs")
    @RequireAdminType({0, 2})
    public Result<PageResult<JobListVO>> listAllJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer jobType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(adminService.listAllJobs(keyword, status, jobType, page, size));
    }

    /**
     * 强制下架/恢复职位
     */
    @PutMapping("/jobs/{id}/status")
    @RequireAdminType({0, 2})
    public Result<?> updateJobStatus(@PathVariable Long id,
                                     @RequestBody com.wcc.pojo.dto.JobStatusDTO dto) {
        adminService.updateJobStatus(id, dto.getStatus());
        return Result.ok(null);
    }

    // ==================== 模板管理（超级 + 运营） ====================

    /**
     * 模板列表（管理员）
     */
    @GetMapping("/templates")
    @RequireAdminType({0, 1})
    public Result<List<TemplateVO>> listTemplates() {
        return Result.ok(adminService.listTemplates());
    }

    /**
     * 模板详情
     */
    @GetMapping("/templates/{id}")
    @RequireAdminType({0, 1})
    public Result<TemplateDetailVO> getTemplate(@PathVariable Long id) {
        return Result.ok(adminService.getTemplate(id));
    }

    /**
     * 新增模板
     */
    @PostMapping("/templates")
    @RequireAdminType({0, 1})
    public Result<Long> createTemplate(@RequestBody TemplateDTO dto) {
        return Result.ok(adminService.createTemplate(UserContext.getUserId(), dto));
    }

    /**
     * 更新模板
     */
    @PutMapping("/templates/{id}")
    @RequireAdminType({0, 1})
    public Result<?> updateTemplate(@PathVariable Long id, @RequestBody TemplateDTO dto) {
        adminService.updateTemplate(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    /**
     * 删除模板（软删除）
     */
    @DeleteMapping("/templates/{id}")
    @RequireAdminType({0, 1})
    public Result<?> deleteTemplate(@PathVariable Long id) {
        adminService.deleteTemplate(id);
        return Result.ok(null);
    }

    // ==================== 字典管理（超级 + 运营） ====================

    /**
     * 字典列表（全部项，含停用）
     */
    @GetMapping("/dicts")
    @RequireAdminType({0, 1})
    public Result<List<SysDictionary>> listDicts() {
        return Result.ok(sysDictionaryService.listAll());
    }

    /**
     * 新增字典项
     */
    @PostMapping("/dicts")
    @RequireAdminType({0, 1})
    @AuditLog("新增字典项")
    public Result<?> createDict(@RequestBody DictDTO dto) {
        sysDictionaryService.create(dto, UserContext.getUserId());
        return Result.ok(null);
    }

    /**
     * 更新字典项
     */
    @PutMapping("/dicts/{id}")
    @RequireAdminType({0, 1})
    @AuditLog("更新字典项")
    public Result<?> updateDict(@PathVariable Long id, @RequestBody DictDTO dto) {
        sysDictionaryService.update(id, dto, UserContext.getUserId());
        return Result.ok(null);
    }

    /**
     * 删除字典项
     */
    @DeleteMapping("/dicts/{id}")
    @RequireAdminType({0, 1})
    @AuditLog("删除字典项")
    public Result<?> deleteDict(@PathVariable Long id) {
        sysDictionaryService.delete(id);
        return Result.ok(null);
    }

    // ==================== 管理员管理（仅超级管理员） ====================

    /**
     * 管理员列表
     */
    @GetMapping("/admins")
    @RequireAdminType({0})
    public Result<List<AdminVO>> listAdmins() {
        return Result.ok(adminService.listAdmins());
    }

    /**
     * 创建子管理员
     */
    @PostMapping("/admins")
    @RequireAdminType({0})
    @AuditLog("创建管理员")
    public Result<?> createAdmin(@RequestBody AdminDTO dto) {
        adminService.createAdmin(dto);
        return Result.ok(null);
    }

    /**
     * 更新子管理员（职能 / 显示名 / 重置密码）
     */
    @PutMapping("/admins/{id}")
    @RequireAdminType({0})
    @AuditLog("更新管理员")
    public Result<?> updateAdmin(@PathVariable Long id, @RequestBody AdminDTO dto) {
        adminService.updateAdmin(id, dto);
        return Result.ok(null);
    }

    /**
     * 删除子管理员
     */
    @DeleteMapping("/admins/{id}")
    @RequireAdminType({0})
    @AuditLog("删除管理员")
    public Result<?> deleteAdmin(@PathVariable Long id) {
        adminService.deleteAdmin(id);
        return Result.ok(null);
    }
}
