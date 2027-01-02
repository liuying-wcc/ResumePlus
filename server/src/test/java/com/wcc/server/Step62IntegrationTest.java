package com.wcc.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiJobContextDTO;
import com.wcc.pojo.dto.AiRecommendStepDTO;
import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.pojo.vo.ContentCreateVO;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.SuggestionApplyVO;
import com.wcc.pojo.vo.VersionVO;
import com.wcc.server.config.properties.AiServiceProperties;
import com.wcc.server.service.AiContextReadService;
import com.wcc.server.service.AiRecommendService;
import com.wcc.server.service.JobService;
import com.wcc.server.service.ProfileItemService;
import com.wcc.server.service.ResumeContentService;
import com.wcc.server.service.ResumePatch;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.service.ResumeService;
import com.wcc.server.service.ResumeSuggestions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 步骤 6.2 真实 MySQL + Redis + 8080 内部接口端到端自验收测试（仅在 -Dlive.db.test=true 时执行，结束 100% 清理测试数据）。
 */
@EnabledIfSystemProperty(named = "live.db.test", matches = "true")
class Step62IntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void verifyDualLayerOptimisticLockSuggestions409AndPrivacyIsolation() throws Exception {
        SpringApplication app = new SpringApplication(ServerApplication.class);
        try (ConfigurableApplicationContext ctx = app.run(
                "--server.port=0",
                "--spring.task.scheduling.enabled=false")) {
            JdbcTemplate db = ctx.getBean(JdbcTemplate.class);
            ResumeService resumeService = ctx.getBean(ResumeService.class);
            ResumeContentService contentService = ctx.getBean(ResumeContentService.class);
            ResumeSuggestions suggestions = ctx.getBean(ResumeSuggestions.class);
            AiContextReadService aiContext = ctx.getBean(AiContextReadService.class);
            AiRecommendService aiRecommend = ctx.getBean(AiRecommendService.class);
            JobService jobService = ctx.getBean(JobService.class);
            ProfileItemService profileItemService = ctx.getBean(ProfileItemService.class);
            AiServiceProperties aiProps = ctx.getBean(AiServiceProperties.class);

            Long ownerId = db.queryForObject(
                    "SELECT id FROM sys_user WHERE owner_slot = 1 AND is_deleted = 0 LIMIT 1", Long.class);
            assertNotNull(ownerId);
            Long templateId = db.queryForObject(
                    "SELECT id FROM template WHERE is_deleted = 0 ORDER BY id ASC LIMIT 1", Long.class);
            assertNotNull(templateId);

            Long beforeResumes = db.queryForObject("SELECT COUNT(*) FROM resume", Long.class);
            Long beforeContents = db.queryForObject("SELECT COUNT(*) FROM resume_content", Long.class);
            Long beforeJobs = db.queryForObject("SELECT COUNT(*) FROM user_job", Long.class);
            Long beforeProfiles = db.queryForObject("SELECT COUNT(*) FROM profile_item", Long.class);
            Long beforeSuggestions = db.queryForObject("SELECT COUNT(*) FROM resume_ai_suggestion", Long.class);

            Long testResumeId = null;
            Long testJobId = null;
            Long testConvId = null;
            List<Long> testProfileIds = new ArrayList<>();
            List<String> testIdemKeys = new ArrayList<>();
            List<String> testRequestIds = new ArrayList<>();

            try {
                // =========================================================
                // 1. 双层乐观锁验证（resume.version + resume_content.version）
                // =========================================================
                String createKey = "test-62-resume-" + UUID.randomUUID();
                testIdemKeys.add(createKey);
                testResumeId = resumeService.createResume(
                        ownerId,
                        ResumeCreateDTO.builder().title("6.2 验收临时简历").templateId(templateId).build(),
                        null,
                        createKey);
                final Long finalResumeId = testResumeId;

                ResumeDetailVO detail = resumeService.getResumeDetail(testResumeId, ownerId);
                assertEquals(1L, detail.getVersion());
                assertEquals(9, detail.getContent().size());
                assertTrue(detail.getContent().stream().allMatch(c -> Long.valueOf(1L).equals(c.getVersion())));

                ContentVO basicMod = findByType(detail, ModuleTypeEnum.BASIC);
                ContentVO summaryMod = findByType(detail, ModuleTypeEnum.SUMMARY);
                ContentVO workMod = findByType(detail, ModuleTypeEnum.WORK);
                ContentVO projectMod = findByType(detail, ModuleTypeEnum.PROJECT);
                ContentVO opensourceMod = findByType(detail, ModuleTypeEnum.OPENSOURCE);

                // 同简历两不同模块并行保存：各自 contentVersion 1->2，resumeVersion 保持 1 互不冲突
                VersionVO vSum = contentService.updateModule(finalResumeId, ownerId, summaryMod.getId(),
                        Map.of("items", List.of(Map.of("id", "item-s1", "content", "<p>初始总结</p>"))), 1L);
                assertEquals(1L, vSum.resumeVersion());
                assertEquals(2L, vSum.contentVersion());

                Map<String, Object> workInitial = Map.of("items", List.of(Map.of(
                        "company", "星辰科技", "role", "后端工程师", "department", "基础架构",
                        "startDate", "2023.06", "endDate", "", "isCurrent", true,
                        "techStack", List.of("Java", "Spring Boot"),
                        "bullets", List.of(Map.of("id", "item-w1", "content", "<p>核心订单系统，联系 dev@corp.com</p>")))));
                VersionVO vWork = contentService.updateModule(finalResumeId, ownerId, workMod.getId(), workInitial, 1L);
                assertEquals(1L, vWork.resumeVersion());
                assertEquals(2L, vWork.contentVersion());

                // 同一模块带旧 version=1 必返 409 CONFLICT
                BaseException staleModEx = assertThrows(BaseException.class, () ->
                        contentService.updateModule(finalResumeId, ownerId, workMod.getId(), workInitial, 1L));
                assertEquals(ErrorCode.CONFLICT, staleModEx.getErrorCode());

                // 元信息更新递增 resume.version 1->2，旧版本 1 必返 409
                VersionVO vMeta = resumeService.updateResume(finalResumeId, ownerId,
                        ResumeUpdateDTO.builder().title("6.2 验收简历-改名").version(1L).build());
                assertEquals(2L, vMeta.resumeVersion());
                BaseException staleMetaEx = assertThrows(BaseException.class, () ->
                        resumeService.updateResume(finalResumeId, ownerId,
                                ResumeUpdateDTO.builder().title("旧版本覆盖").version(1L).build()));
                assertEquals(ErrorCode.CONFLICT, staleMetaEx.getErrorCode());

                // 新增 CUSTOM 模块：旧 version=1 必返 409；正确 version=2 成功且递增为 3
                assertEquals(ErrorCode.CONFLICT, assertThrows(BaseException.class, () ->
                        contentService.createModule(finalResumeId, ownerId, ModuleTypeEnum.CUSTOM.getCode(),
                                Map.of("title", "测试自定义", "content", "<p>hi</p>"), 1L)).getErrorCode());
                ContentCreateVO createdCustom = contentService.createModule(finalResumeId, ownerId,
                        ModuleTypeEnum.CUSTOM.getCode(), Map.of("title", "测试自定义", "content", "<p>hi</p>"), 2L);
                assertEquals(3L, createdCustom.resumeVersion());
                assertEquals(1L, createdCustom.content().getVersion());

                // 排序：旧 version=2 必返 409；正确 version=3 成功递增为 4
                ResumeDetailVO afterAdd = resumeService.getResumeDetail(testResumeId, ownerId);
                List<Long> nonBasicIds = afterAdd.getContent().stream()
                        .filter(c -> !ModuleTypeEnum.BASIC.getCode().equals(c.getModuleType()))
                        .map(ContentVO::getId).toList();
                List<Long> swapped = new ArrayList<>(nonBasicIds);
                Long firstId = swapped.remove(0);
                swapped.add(firstId);
                assertEquals(ErrorCode.CONFLICT, assertThrows(BaseException.class, () ->
                        contentService.reorder(finalResumeId, ownerId, swapped, 2L)).getErrorCode());
                VersionVO vOrder = contentService.reorder(finalResumeId, ownerId, swapped, 3L);
                assertEquals(4L, vOrder.resumeVersion());

                // 删除 CUSTOM：旧 version=3 必返 409；正确 version=4 成功递增为 5；删内置模块返 400
                assertEquals(ErrorCode.CONFLICT, assertThrows(BaseException.class, () ->
                        contentService.deleteModule(finalResumeId, ownerId, createdCustom.content().getId(), 3L)).getErrorCode());
                VersionVO vDel = contentService.deleteModule(finalResumeId, ownerId, createdCustom.content().getId(), 4L);
                assertEquals(5L, vDel.resumeVersion());
                assertEquals(ErrorCode.INVALID_ARGUMENT, assertThrows(BaseException.class, () ->
                        contentService.deleteModule(finalResumeId, ownerId, workMod.getId(), 5L)).getErrorCode());

                // 预填 PROJECT（含公开链接 + 自由文本链接）和 OPENSOURCE（含 2 个公开链接）
                contentService.updateModule(testResumeId, ownerId, projectMod.getId(),
                        Map.of("items", List.of(Map.of(
                                "name", "高并发网关", "role", "负责人", "startDate", "2024.01", "endDate", "2024.12",
                                "isCurrent", false, "link", "https://github.com/demo/gateway",
                                "techStack", List.of("Netty"), "description", "说明见 https://secret.internal/doc",
                                "highlights", List.of(Map.of("id", "item-p1", "content", "<p>QPS 5 万</p>"))))), 1L);
                contentService.updateModule(testResumeId, ownerId, opensourceMod.getId(),
                        Map.of("items", List.of(Map.of(
                                "projectName", "Spring Cloud", "date", "2024.08",
                                "projectUrl", "https://github.com/spring-cloud/spring-cloud-gateway",
                                "contributionUrl", "https://github.com/spring-cloud/spring-cloud-gateway/pull/101",
                                "description", "<p>修复路由刷新竞态</p>"))), 1L);

                // =========================================================
                // 2. 路线 B 补丁 + base_hash/base_order + 409 安全采纳 + 方案 B 跨轮保留
                // =========================================================
                db.update("""
                        INSERT INTO ai_conversation(user_id, title, title_source, model_code, last_used_at, is_deleted)
                        VALUES (?, ?, 'AUTO', 'DS_V41_FLASH', UTC_TIMESTAMP(3), 0)
                        """, ownerId, "6.2 验收临时会话");
                testConvId = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
                String req1 = UUID.randomUUID().toString();
                testRequestIds.add(req1);
                insertRun(db, ownerId, testConvId, req1, "RUNNING", "{\"allowReadProfile\":false}");

                ResumeReadService.Query q1 = new ResumeReadService.Query(ownerId, testResumeId, req1);
                suggestions.bind(q1, testConvId, List.of());

                // 验证 read-resume 3 个公开链接未脱敏，自由文本链接与邮箱仍脱敏
                Map<String, Object> readRes = suggestions.read(q1, null);
                String readJson = JSON.writeValueAsString(readRes);
                assertTrue(readJson.contains("https://github.com/demo/gateway"));
                assertTrue(readJson.contains("https://github.com/spring-cloud/spring-cloud-gateway"));
                assertTrue(readJson.contains("https://github.com/spring-cloud/spring-cloud-gateway/pull/101"));
                assertFalse(readJson.contains("https://secret.internal/doc"));
                assertFalse(readJson.contains("dev@corp.com"));

                // 验证尝试删除内置模块 EDU 必被拒绝（422 Correction）
                ResumeDetailVO liveBeforePatch = resumeService.getResumeDetail(testResumeId, ownerId);
                ContentVO eduMod = findByType(liveBeforePatch, ModuleTypeEnum.EDU);
                List<Map<String, Object>> sectionsMinusEdu = new ArrayList<>();
                for (ContentVO c : liveBeforePatch.getContent()) {
                    if (c.getId().equals(eduMod.getId())) continue;
                    sectionsMinusEdu.add(buildNoopSection(c));
                }
                ResumePatch badDeletePatch = JSON.convertValue(
                        Map.of("deleted", List.of(eduMod.getId().toString()), "sections", sectionsMinusEdu),
                        ResumePatch.class);
                ResumePatch.Correction delEx = assertThrows(ResumePatch.Correction.class,
                        () -> suggestions.submit(q1, badDeletePatch));
                assertEquals("BUILTIN_SECTION_IMMUTABLE", delEx.reason);

                // 提交覆盖 BASIC.intent / WORK / PROJECT / OPENSOURCE / ADD CUSTOM / REORDER 的完整路线 B 补丁
                List<Map<String, Object>> fullSections = new ArrayList<>();
                for (ContentVO c : liveBeforePatch.getContent()) {
                    ModuleTypeEnum type = resolveType(c.getModuleType());
                    if (type == ModuleTypeEnum.BASIC) {
                        fullSections.add(Map.of("id", c.getId().toString(), "type", "BASIC",
                                "fields", Map.of("position", "资深 Java 架构师")));
                    } else if (type == ModuleTypeEnum.WORK) {
                        fullSections.add(Map.of("id", c.getId().toString(), "type", "WORK",
                                "fields", Map.of(),
                                "entries", List.of(Map.of("source", 1, "fields", Map.of(
                                        "techStack", List.of("Java", "Spring Boot", "Kafka"),
                                        "bullets", List.of(Map.of("id", "item-w1", "content", "<p>重构核心订单链路，对接 [已隐藏]</p>")))))));
                    } else if (type == ModuleTypeEnum.PROJECT) {
                        fullSections.add(Map.of("id", c.getId().toString(), "type", "PROJECT",
                                "fields", Map.of(),
                                "entries", List.of(Map.of("source", 1, "fields", Map.of(
                                        "link", "https://github.com/demo/gateway-pro",
                                        "highlights", List.of("<p>峰值 QPS 提升至 12 万</p>"))))));
                    } else {
                        fullSections.add(buildNoopSection(c));
                    }
                }
                // 交换第 1、2 个非 BASIC 模块触发 REORDER，并追加 CUSTOM 触发 ADD
                Map<String, Object> moved = fullSections.remove(1);
                fullSections.add(2, moved);
                fullSections.add(Map.of("type", "CUSTOM", "fields",
                        Map.of("title", "AI 推荐专利", "content", "<p>发明专利 1 项</p>")));

                ResumePatch goodPatch = JSON.convertValue(
                        Map.of("deleted", List.of(), "sections", fullSections), ResumePatch.class);
                Map<String, Object> submitResult = suggestions.submit(q1, goodPatch);
                assertEquals(5, submitResult.get("suggestionCount")); // BASIC + WORK + PROJECT + ADD CUSTOM + REORDER

                // 核验 DB 中 base_hash 均为 64 位且 ADD/REORDER 写入了 base_order
                List<Map<String, Object>> storedRows = db.queryForList(
                        "SELECT id, operation, base_hash, base_order FROM resume_ai_suggestion WHERE request_id = ?", req1);
                assertEquals(5, storedRows.size());
                for (Map<String, Object> r : storedRows) {
                    assertEquals(64, String.valueOf(r.get("base_hash")).length());
                    if ("ADD".equals(r.get("operation")) || "REORDER".equals(r.get("operation"))) {
                        assertNotNull(r.get("base_order"));
                    }
                }

                // 结束 req1 为 SUCCEEDED；再插一轮纯 QA（SUCCEEDED 无建议）和一轮 FAILED → 验证方案 B 原建议完整保留
                db.update("UPDATE ai_run SET status = 'SUCCEEDED' WHERE request_id = ?", req1);
                String reqQa = UUID.randomUUID().toString();
                String reqFail = UUID.randomUUID().toString();
                testRequestIds.add(reqQa);
                testRequestIds.add(reqFail);
                insertRun(db, ownerId, testConvId, reqQa, "SUCCEEDED", "{}");
                insertRun(db, ownerId, testConvId, reqFail, "FAILED", "{}");

                List<ObjectNode> visibleCards = suggestions.list(ownerId, testResumeId, testConvId);
                assertEquals(5, visibleCards.size());
                assertTrue(visibleCards.stream().noneMatch(c -> c.path("stale").asBoolean()));

                // 正常采纳 PROJECT 建议：落库无损保留 link、递增版本、建议硬删
                ObjectNode projCard = findCard(visibleCards, "UPDATE", projectMod.getId());
                SuggestionApplyVO appliedProj = suggestions.resolve(ownerId, testResumeId, testConvId,
                        Long.parseLong(projCard.path("id").asText()), true);
                assertEquals("UPDATE", appliedProj.operation());
                assertEquals(6L, appliedProj.resumeVersion());
                assertEquals(3L, appliedProj.contentVersion());
                assertTrue(JSON.writeValueAsString(appliedProj.content().getModuleData())
                        .contains("https://github.com/demo/gateway-pro"));

                // 手动修改 BASIC.phone（不动 intent）→ BASIC 建议不误报过期，采纳后新 phone 完整保留！
                Map<String, Object> basicModifiedPhone = new LinkedHashMap<>(basicMod.getModuleData());
                basicModifiedPhone.put("phone", "13912345678");
                contentService.updateModule(testResumeId, ownerId, basicMod.getId(), basicModifiedPhone, 1L);
                ObjectNode basicCard = findCard(suggestions.list(ownerId, testResumeId, testConvId), "UPDATE", basicMod.getId());
                assertFalse(basicCard.path("stale").asBoolean());
                SuggestionApplyVO appliedBasic = suggestions.resolve(ownerId, testResumeId, testConvId,
                        Long.parseLong(basicCard.path("id").asText()), true);
                assertEquals("13912345678", appliedBasic.content().getModuleData().get("phone"));
                assertEquals("资深 Java 架构师", ((Map<?, ?>) appliedBasic.content().getModuleData().get("intent")).get("position"));

                // 手动修改 WORK 后，WORK 建议标为 stale=true 且采纳必返 409，手动修改内容丝毫未损，建议不误删！
                Map<String, Object> workManual = Map.of("items", List.of(Map.of(
                        "company", "手动修改公司名", "role", "后端工程师", "department", "基础架构",
                        "startDate", "2023.06", "endDate", "", "isCurrent", true,
                        "techStack", List.of("Java"),
                        "bullets", List.of(Map.of("id", "item-w1", "content", "<p>我的手动修改</p>")))));
                contentService.updateModule(testResumeId, ownerId, workMod.getId(), workManual, 2L);
                ObjectNode staleWorkCard = findCard(suggestions.list(ownerId, testResumeId, testConvId), "UPDATE", workMod.getId());
                assertTrue(staleWorkCard.path("stale").asBoolean());
                Long workCardId = Long.parseLong(staleWorkCard.path("id").asText());
                Long finalConvId = testConvId;
                assertEquals(ErrorCode.CONFLICT, assertThrows(BaseException.class, () ->
                        suggestions.resolve(ownerId, finalResumeId, finalConvId, workCardId, true)).getErrorCode());
                ContentVO workAfterBlocked = findByType(resumeService.getResumeDetail(testResumeId, ownerId), ModuleTypeEnum.WORK);
                assertTrue(JSON.writeValueAsString(workAfterBlocked.getModuleData()).contains("手动修改公司名"));
                assertEquals(1, db.queryForObject(
                        "SELECT COUNT(*) FROM resume_ai_suggestion WHERE id = ?", Integer.class, workCardId));

                // 正常采纳 ADD CUSTOM → 成功，随后同批 REORDER 因顺序基线已变必返 409！
                ObjectNode addCard = findCardByOp(suggestions.list(ownerId, testResumeId, testConvId), "ADD");
                SuggestionApplyVO appliedAdd = suggestions.resolve(ownerId, testResumeId, testConvId,
                        Long.parseLong(addCard.path("id").asText()), true);
                assertEquals("ADD", appliedAdd.operation());
                ObjectNode reorderCard = findCardByOp(suggestions.list(ownerId, testResumeId, testConvId), "REORDER");
                assertTrue(reorderCard.path("stale").asBoolean());
                Long reorderCardId = Long.parseLong(reorderCard.path("id").asText());
                assertEquals(ErrorCode.CONFLICT, assertThrows(BaseException.class, () ->
                        suggestions.resolve(ownerId, finalResumeId, finalConvId, reorderCardId, true)).getErrorCode());

                // =========================================================
                // 3. 隐私隔离 & 8080 真实内部工具 HTTP 接口 & 分步推荐未关联 400
                // =========================================================
                // 未关联岗位调用分步推荐必返 400
                assertEquals(ErrorCode.INVALID_ARGUMENT, assertThrows(BaseException.class, () ->
                        aiRecommend.step(ownerId, new AiRecommendStepDTO(finalResumeId, "BASIC", null, List.of())))
                        .getErrorCode());

                // 创建带敏感 notes 的测试岗位 + 带 source_detail 的基础简历素材
                String jobKey = "test-62-job-" + UUID.randomUUID();
                testIdemKeys.add(jobKey);
                testJobId = jobService.save(ownerId, null, jobKey, new JobService.Draft(
                        "星云科技", "高级后端", "支付部", "杭州", "35-45K", "Boss", "",
                        "负责高并发交易系统研发", "INTERNAL_SECRET_NOTE_NEVER_EXPOSE"));
                AiJobContextDTO jobCtx = aiContext.readJobContext(ownerId, testJobId, true).orElseThrow();
                assertEquals("星云科技", jobCtx.company());
                assertFalse(JSON.writeValueAsString(jobCtx).contains("INTERNAL_SECRET_NOTE_NEVER_EXPOSE"));

                // 归档岗位关联简历后调分步推荐必返 400
                jobService.bind(ownerId, testResumeId, new JobService.Binding(testJobId, null));
                jobService.archive(ownerId, testJobId, true);
                assertEquals(ErrorCode.INVALID_ARGUMENT, assertThrows(BaseException.class, () ->
                        aiRecommend.step(ownerId, new AiRecommendStepDTO(finalResumeId, "BASIC", null, List.of())))
                        .getErrorCode());
                jobService.archive(ownerId, testJobId, false);

                // 创建 2 条测试基础简历素材（work 含 source_detail + opensource 含公开链接）
                var workDto = new com.wcc.pojo.dto.ProfileItemSaveDTO();
                workDto.setCategory(ProfileCategoryEnum.WORK.getKey());
                workDto.setData(Map.of(
                        "company", "素材公司", "role", "研发", "startDate", "2022.01", "endDate", "2023.01",
                        "isCurrent", false, "techStack", List.of("Go"),
                        "bullets", List.of(Map.of("id", "item-pw1", "content", "<p>联系 phone 13800138000</p>"))));
                var workItem = profileItemService.create(ownerId, workDto);
                testProfileIds.add(workItem.getId());
                db.update("UPDATE profile_item SET source_detail = '{\"note\":\"PRIVATE_SOURCE_DETAIL_NEVER_EXPOSE\"}' WHERE id = ?",
                        workItem.getId());

                var osDto = new com.wcc.pojo.dto.ProfileItemSaveDTO();
                osDto.setCategory(ProfileCategoryEnum.OPENSOURCE.getKey());
                osDto.setData(Map.of(
                        "projectName", "OpenRepo", "date", "2024.05",
                        "projectUrl", "https://github.com/open/repo",
                        "contributionUrl", "https://github.com/open/repo/pull/9",
                        "description", "<p>优化吞吐</p>"));
                var osItem = profileItemService.create(ownerId, osDto);
                testProfileIds.add(osItem.getId());
                db.update("UPDATE profile_item SET source_detail = '{\"note\":\"ANOTHER_PRIVATE_SOURCE\"}' WHERE id = ?",
                        osItem.getId());

                // 真实 HTTP 调 127.0.0.1:8080/internal/ai/tools/read-profile-items 验证 403 / 200 与隐私隔离
                String reqProf = UUID.randomUUID().toString();
                testRequestIds.add(reqProf);
                insertRun(db, ownerId, testConvId, reqProf, "RUNNING", "{\"allowReadProfile\":false}");

                HttpClient http = HttpClient.newHttpClient();
                String token = aiProps.getInternalToken();
                Map<String, Object> readBody = Map.of(
                        "query", Map.of("userId", ownerId, "resumeId", testResumeId, "requestId", reqProf),
                        "categories", List.of("work", "opensource"));

                HttpResponse<String> respOff = postInternal(http, token, "/internal/ai/tools/read-profile-items", readBody);
                assertEquals(403, respOff.statusCode());

                // 开启 allowReadProfile=true：请求 info 仍 403；请求 work/opensource 返回 200 且零 source_detail / 零手机号 / 公开链接放行
                db.update("UPDATE ai_run SET run_config = '{\"allowReadProfile\":true}' WHERE request_id = ?", reqProf);
                Map<String, Object> infoBody = Map.of(
                        "query", Map.of("userId", ownerId, "resumeId", testResumeId, "requestId", reqProf),
                        "categories", List.of("info"));
                assertEquals(403, postInternal(http, token, "/internal/ai/tools/read-profile-items", infoBody).statusCode());

                HttpResponse<String> respOn = postInternal(http, token, "/internal/ai/tools/read-profile-items", readBody);
                assertEquals(200, respOn.statusCode());
                String profBody = respOn.body();
                assertTrue(profBody.contains("https://github.com/open/repo"));
                assertTrue(profBody.contains("https://github.com/open/repo/pull/9"));
                assertTrue(profBody.contains("[已隐藏]"));
                assertFalse(profBody.contains("13800138000"));
                assertFalse(profBody.contains("PRIVATE_SOURCE_DETAIL_NEVER_EXPOSE"));
                assertFalse(profBody.contains("ANOTHER_PRIVATE_SOURCE"));
                assertFalse(profBody.contains("\"info\""));
            } finally {
                // 100% 物理清理本次测试产生的所有记录
                if (testConvId != null) {
                    db.update("DELETE FROM resume_ai_suggestion WHERE conversation_id = ?", testConvId);
                    db.update("DELETE FROM resume_ai_conversation WHERE conversation_id = ?", testConvId);
                    db.update("DELETE FROM ai_run WHERE conversation_id = ?", testConvId);
                    db.update("DELETE FROM ai_conversation WHERE id = ?", testConvId);
                }
                for (String reqId : testRequestIds) {
                    db.update("DELETE FROM resume_ai_suggestion WHERE request_id = ?", reqId);
                    db.update("DELETE FROM ai_run WHERE request_id = ?", reqId);
                }
                if (testResumeId != null) {
                    db.update("DELETE FROM resume_content WHERE resume_id = ?", testResumeId);
                    db.update("DELETE FROM resume WHERE id = ?", testResumeId);
                }
                if (testJobId != null) {
                    db.update("DELETE FROM user_job WHERE id = ?", testJobId);
                }
                for (Long pid : testProfileIds) {
                    db.update("DELETE FROM profile_item WHERE id = ?", pid);
                }
                for (String key : testIdemKeys) {
                    db.update("DELETE FROM write_request WHERE user_id = ? AND request_id = ?", ownerId, key);
                }
                db.update("DELETE FROM write_request WHERE user_id = ? AND request_id LIKE 'test-62-%'", ownerId);
            }

            // 核验清理后库内行数与测试前完全一致
            assertEquals(beforeResumes, db.queryForObject("SELECT COUNT(*) FROM resume", Long.class));
            assertEquals(beforeContents, db.queryForObject("SELECT COUNT(*) FROM resume_content", Long.class));
            assertEquals(beforeJobs, db.queryForObject("SELECT COUNT(*) FROM user_job", Long.class));
            assertEquals(beforeProfiles, db.queryForObject("SELECT COUNT(*) FROM profile_item", Long.class));
            assertEquals(beforeSuggestions, db.queryForObject("SELECT COUNT(*) FROM resume_ai_suggestion", Long.class));
            assertEquals(0L, db.queryForObject(
                    "SELECT COUNT(*) FROM write_request WHERE request_id LIKE 'test-62-%'", Long.class));
        }
    }

    private static void insertRun(
            JdbcTemplate db, Long userId, Long convId, String requestId, String status, String runConfig) {
        db.update("""
                INSERT INTO ai_run(
                    user_id, conversation_id, request_id, client_message_id, request_hash,
                    model_code, run_config, status, active_until, started_at
                ) VALUES (?, ?, ?, ?, ?, 'DS_V41_FLASH', ?, ?, TIMESTAMPADD(MINUTE, 5, UTC_TIMESTAMP(3)), UTC_TIMESTAMP(3))
                """,
                userId, convId, requestId, "cmsg-" + requestId.substring(0, 12),
                "0".repeat(64), runConfig, status);
    }

    private static HttpResponse<String> postInternal(
            HttpClient client, String token, String path, Object body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8080" + path))
                .header("Content-Type", "application/json")
                .header("X-AI-Service-Token", token)
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static ContentVO findByType(ResumeDetailVO detail, ModuleTypeEnum type) {
        return detail.getContent().stream()
                .filter(c -> type.getCode().equals(c.getModuleType()))
                .findFirst()
                .orElseThrow();
    }

    private static ModuleTypeEnum resolveType(Integer code) {
        return java.util.Arrays.stream(ModuleTypeEnum.values())
                .filter(t -> t.getCode().equals(code))
                .findFirst()
                .orElseThrow();
    }

    private static Map<String, Object> buildNoopSection(ContentVO c) {
        ModuleTypeEnum type = resolveType(c.getModuleType());
        if (type == ModuleTypeEnum.BASIC || type == ModuleTypeEnum.CUSTOM) {
            return Map.of("id", c.getId().toString(), "type", type.name(), "fields", Map.of());
        }
        List<?> items = c.getModuleData() != null && c.getModuleData().get("items") instanceof List<?> l ? l : List.of();
        List<Map<String, Object>> entries = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            entries.add(Map.of("source", i + 1, "fields", Map.of()));
        }
        return Map.of("id", c.getId().toString(), "type", type.name(), "fields", Map.of(), "entries", entries);
    }

    private static ObjectNode findCard(List<ObjectNode> cards, String op, Long contentId) {
        return cards.stream()
                .filter(c -> op.equals(c.path("operation").asText())
                        && contentId.toString().equals(c.path("contentId").asText()))
                .findFirst()
                .orElseThrow();
    }

    private static ObjectNode findCardByOp(List<ObjectNode> cards, String op) {
        return cards.stream()
                .filter(c -> op.equals(c.path("operation").asText()))
                .findFirst()
                .orElseThrow();
    }
}
