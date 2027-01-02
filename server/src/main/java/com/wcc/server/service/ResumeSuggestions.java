package com.wcc.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiReference;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.SuggestionApplyVO;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.service.ResumeReadService.Query;
import com.wcc.server.utils.CanonicalJsonHasher;
import com.wcc.server.utils.ModuleDocuments;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * AI 简历修改建议服务：
 * - 提交时持久化规范化基线哈希（base_hash / base_order），仅替换本回合暂存，跨回合保留旧建议直至新回合成功提交（方案 B）；
 * - 采纳时锁定正式简历并逐项核验实时基线哈希，一旦模块或顺序已被手动修改即拦截返回 409，绝不覆盖手改内容。
 */
@Service
@RequiredArgsConstructor
public class ResumeSuggestions {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcTemplate db;
    private final ResumeReadService reads;
    private final ResumeConversations links;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;

    private record StoredCard(
            Long id,
            String requestId,
            String operation,
            Long contentId,
            Integer moduleType,
            ObjectNode payload,
            String baseHash,
            String baseOrder) {}

    @Transactional
    public Map<String, Object> submit(Query q, ResumePatch patch) {
        if (patch == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT);
        }
        reads.lockResume(q.resumeId(), q.userId());
        long cid = reads.active(q);

        ObjectNode original = reads.document(q.resumeId());
        ObjectNode edited = original.deepCopy();
        patch.apply(edited);

        List<ResumeChange> changes = ResumeChange.diff(original, edited);
        // 仅清理本回合重试暂存，保留上一成功回合建议直至本回合真正 SUCCEEDED（方案 B）。
        db.update("DELETE FROM resume_ai_suggestion WHERE request_id = ?", q.requestId());
        if (changes.isEmpty()) {
            return Map.of("unchanged", true);
        }

        Map<String, JsonNode> originalById = new HashMap<>();
        List<Long> originalOrderIds = new ArrayList<>();
        ArrayNode orderArray = JsonNodeFactory.instance.arrayNode();
        for (JsonNode row : original.path("content")) {
            String rowId = row.path("id").asText();
            originalById.put(rowId, row);
            if (row.path("moduleType").asInt() != ModuleTypeEnum.BASIC.getCode()) {
                originalOrderIds.add(Long.parseLong(rowId));
                orderArray.add(rowId);
            }
        }
        String orderHash = CanonicalJsonHasher.hashOrder(originalOrderIds);
        String orderJson = orderArray.toString();

        for (ResumeChange change : changes) {
            String baseHash;
            String baseOrder;
            if ("UPDATE".equals(change.operation()) || "DELETE".equals(change.operation())) {
                JsonNode origRow = originalById.get(change.contentId());
                if (origRow == null) {
                    throw new BaseException(ErrorCode.CONFLICT, "原模块基线已失效，请重新生成建议");
                }
                ModuleTypeEnum kind = ResumeReadService.resolveModuleType(origRow.path("moduleType").asInt());
                baseHash = CanonicalJsonHasher.hashModule(kind, origRow.path("moduleData"));
                baseOrder = null;
            } else {
                baseHash = orderHash;
                baseOrder = orderJson;
            }
            Long targetContentId = change.contentId() == null ? null : Long.parseLong(change.contentId());
            db.update("""
                    INSERT INTO resume_ai_suggestion(
                        user_id, resume_id, conversation_id, request_id,
                        operation, content_id, module_type, payload, base_hash, base_order
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    q.userId(), q.resumeId(), cid, q.requestId(),
                    change.operation(), targetContentId, change.moduleType(),
                    change.payload().toString(), baseHash, baseOrder);
        }
        return Map.of("suggestionCount", changes.size(), "sections", ResumeReadService.visibleSections(edited));
    }

    /** 查询、引用、采纳和忽略只认最近一次「有建议的成功回合」（方案 B 跨回合生命周期）。 */
    private List<StoredCard> currentCards(Long uid, Long rid, Long cid) {
        links.check(uid, rid, cid);
        return db.query("""
                SELECT s.id, s.request_id, s.operation, s.content_id, s.module_type,
                       s.payload, s.base_hash, s.base_order
                FROM resume_ai_suggestion s JOIN (
                    SELECT a.request_id, a.user_id, a.resume_id, a.conversation_id
                    FROM resume_ai_suggestion a JOIN ai_run r ON r.request_id = a.request_id
                    WHERE a.user_id = ? AND a.resume_id = ? AND a.conversation_id = ?
                      AND r.status = 'SUCCEEDED'
                      AND r.conversation_id = a.conversation_id AND r.user_id = a.user_id
                    ORDER BY r.id DESC LIMIT 1
                ) latest USING (request_id, user_id, resume_id, conversation_id)
                ORDER BY s.id
                """,
                (rs, i) -> {
                    try {
                        ObjectNode payload = (ObjectNode) JSON.readTree(rs.getString("payload"));
                        return new StoredCard(
                                rs.getLong("id"),
                                rs.getString("request_id"),
                                rs.getString("operation"),
                                rs.getObject("content_id", Long.class),
                                rs.getObject("module_type", Integer.class),
                                payload,
                                rs.getString("base_hash"),
                                rs.getString("base_order"));
                    } catch (JsonProcessingException e) {
                        throw new IllegalStateException("建议载荷反序列化失败", e);
                    }
                }, uid, rid, cid);
    }

    @Transactional
    public List<ObjectNode> list(Long uid, Long rid, Long cid) {
        reads.lockResume(rid, uid);
        if (reads.busy(rid, uid)) {
            return List.of();
        }
        List<StoredCard> cards = currentCards(uid, rid, cid);
        if (cards.isEmpty()) {
            return List.of();
        }

        List<ResumeContent> liveRows = activeRows(rid);
        Map<Long, ResumeContent> liveById = new HashMap<>();
        List<Long> liveOrderIds = new ArrayList<>();
        for (ResumeContent row : liveRows) {
            liveById.put(row.getId(), row);
            if (row.getModuleType() != ModuleTypeEnum.BASIC) {
                liveOrderIds.add(row.getId());
            }
        }
        String liveOrderHash = CanonicalJsonHasher.hashOrder(liveOrderIds);

        List<ObjectNode> result = new ArrayList<>(cards.size());
        for (StoredCard card : cards) {
            ObjectNode view = card.payload().deepCopy();
            view.put("id", card.id().toString());
            view.put("operation", card.operation());
            if (card.contentId() != null) {
                view.put("contentId", card.contentId().toString());
            } else {
                view.putNull("contentId");
            }
            if (card.moduleType() != null) {
                view.put("moduleType", card.moduleType());
            } else {
                view.putNull("moduleType");
            }
            view.put("stale", isStale(card, liveById, liveOrderHash));
            result.add(view);
        }
        return result;
    }

    private boolean isStale(StoredCard card, Map<Long, ResumeContent> liveById, String liveOrderHash) {
        if ("UPDATE".equals(card.operation()) || "DELETE".equals(card.operation())) {
            ResumeContent live = card.contentId() == null ? null : liveById.get(card.contentId());
            if (live == null) {
                return true;
            }
            String liveHash = CanonicalJsonHasher.hashModule(live.getModuleType(), JSON.valueToTree(live.getModuleData()));
            return !Objects.equals(liveHash, card.baseHash());
        }
        return !Objects.equals(liveOrderHash, card.baseHash());
    }

    private static StoredCard find(List<StoredCard> cards, String id) {
        return cards.stream()
                .filter(c -> c.id().toString().equals(id))
                .findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.NOT_FOUND, "建议已失效，请刷新后重试"));
    }

    private static String typeName(StoredCard card) {
        return card.moduleType() != null
                ? ResumeReadService.resolveModuleType(card.moduleType()).name()
                : "ORDER";
    }

    private static JsonNode target(JsonNode document, String id) {
        for (JsonNode row : document.path("content")) {
            if (row.path("id").asText().equals(id)) {
                return row;
            }
        }
        throw new BaseException(ErrorCode.NOT_FOUND, "引用模块已删除，请重新选择");
    }

    private static String note(StoredCard card, JsonNode document) {
        ObjectNode payload = card.payload();
        if (payload.has("order")) {
            StringJoiner names = new StringJoiner(" → ");
            for (JsonNode id : payload.path("order")) {
                JsonNode row = target(document, id.asText());
                ModuleTypeEnum kind = ResumeReadService.resolveModuleType(row.path("moduleType").asInt());
                names.add(kind == ModuleTypeEnum.CUSTOM
                        ? ResumePrivacy.mask(row.at("/moduleData/title").asText(), false, new ArrayList<>())
                        : kind.getName());
            }
            return "建议顺序：" + names;
        }
        if (payload.has("position")) {
            return "新增位置：" + (payload.path("position").asInt() + 1);
        }
        JsonNode hidden = payload.at("/moduleData/headerHidden");
        if (hidden.isBoolean()) {
            return hidden.asBoolean() ? "隐藏基本信息" : "显示基本信息";
        }
        return "";
    }

    private static Map<String, Object> quote(StoredCard card, JsonNode document) {
        String id = card.contentId() == null ? "" : card.contentId().toString();
        if (!id.isEmpty()) {
            target(document, id);
        }
        Map<String, Object> data = Map.of();
        if (card.payload().has("moduleData") && card.moduleType() != null) {
            ModuleTypeEnum kind = ResumeReadService.resolveModuleType(card.moduleType());
            data = ResumeReadService.cleanModuleData(kind, card.payload().get("moduleData"));
        }
        return Map.of(
                "source", "SUGGESTION",
                "operation", card.operation(),
                "type", typeName(card),
                "data", data,
                "contentId", id,
                "note", note(card, document));
    }

    @Transactional
    public Map<String, Object> bind(Query q, Long cid, List<AiReference> references) {
        links.bind(q, cid);
        List<StoredCard> cards = currentCards(q.userId(), q.resumeId(), cid);
        List<Map<String, Object>> selected = new ArrayList<>();
        JsonNode doc = references == null || references.isEmpty() ? null : reads.document(q.resumeId());
        List<Map<String, Object>> sections = null;
        if (references != null) {
            for (AiReference ref : references) {
                if (ref == null || !ref.valid()) {
                    throw new BaseException(ErrorCode.INVALID_ARGUMENT);
                }
                if ("SUGGESTION".equals(ref.source())) {
                    selected.add(quote(find(cards, ref.id()), doc));
                } else {
                    if (sections == null) {
                        sections = ResumeReadService.visibleSections(doc);
                    }
                    Map<String, Object> row = sections.stream()
                            .filter(s -> ref.id().equals(s.get("contentId")))
                            .findFirst()
                            .orElseThrow(() -> new BaseException(ErrorCode.NOT_FOUND));
                    Map<String, Object> item = new HashMap<>(row);
                    item.put("source", "RESUME");
                    selected.add(item);
                }
            }
        }
        List<Map<String, Object>> available = cards.stream()
                .map(c -> Map.<String, Object>of(
                        "id", c.id().toString(),
                        "type", typeName(c),
                        "operation", c.operation()))
                .toList();
        return Map.of("references", selected, "available", available);
    }

    @Transactional
    public Map<String, Object> read(Query q, String suggestionId) {
        reads.lockResume(q.resumeId(), q.userId());
        long cid = reads.active(q);
        JsonNode doc = reads.document(q.resumeId());
        if (suggestionId != null) {
            return quote(find(currentCards(q.userId(), q.resumeId(), cid), suggestionId), doc);
        }
        return Map.of("sections", ResumeReadService.visibleSections(doc));
    }

    /**
     * 采纳或忽略单条建议：
     * - 采纳前强制在 resume 行锁下核验基线哈希，不一致返回 409 且事务回滚（既不覆盖正式稿也不删除建议）；
     * - 采纳/忽略成功后先清理旧批次（prune）再硬删本条建议。
     */
    @Transactional
    public SuggestionApplyVO resolve(Long uid, Long rid, Long cid, Long id, boolean apply) {
        reads.writable(rid, uid);
        StoredCard card = find(currentCards(uid, rid, cid), id.toString());
        SuggestionApplyVO result = apply ? applyCard(uid, rid, card) : null;
        links.prune(cid);
        if (db.update(
                "DELETE FROM resume_ai_suggestion WHERE id = ? AND user_id = ? AND resume_id = ? AND conversation_id = ?",
                id, uid, rid, cid) != 1) {
            throw new BaseException(ErrorCode.CONFLICT, "建议状态已变化，请刷新后重试");
        }
        return result;
    }

    private SuggestionApplyVO applyCard(Long uid, Long rid, StoredCard card) {
        Resume resume = resumeRepository.lambdaQuery()
                .eq(Resume::getId, rid)
                .eq(Resume::getIsDeleted, 0)
                .last("FOR UPDATE")
                .one();
        if (resume == null || !Objects.equals(resume.getUserId(), uid)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }
        List<ResumeContent> liveRows = activeRows(rid);
        return switch (card.operation()) {
            case "UPDATE" -> applyUpdate(resume, liveRows, card);
            case "ADD" -> applyAdd(resume, liveRows, card);
            case "DELETE" -> applyDelete(resume, liveRows, card);
            case "REORDER" -> applyReorder(resume, liveRows, card);
            default -> throw new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的建议操作类型");
        };
    }

    private SuggestionApplyVO applyUpdate(Resume resume, List<ResumeContent> liveRows, StoredCard card) {
        ResumeContent live = liveRows.stream()
                .filter(c -> Objects.equals(c.getId(), card.contentId()))
                .findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.CONFLICT, "对应模块已不存在，该建议已过期"));

        String liveHash = CanonicalJsonHasher.hashModule(live.getModuleType(), JSON.valueToTree(live.getModuleData()));
        if (!Objects.equals(liveHash, card.baseHash())) {
            throw new BaseException(ErrorCode.CONFLICT, "该模块在你编辑后已发生变化，为防止覆盖你的手动修改，已拦截本次采纳");
        }

        JsonNode patchData = card.payload().get("moduleData");
        if (patchData == null || !patchData.isObject()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "建议内容缺失");
        }

        Map<String, Object> nextData;
        if (live.getModuleType() == ModuleTypeEnum.BASIC) {
            // BASIC 仅合并 AI 可改写的 intent / headerHidden，绝不触碰姓名、电话、邮箱、照片或样式配置。
            nextData = new LinkedHashMap<>(live.getModuleData() == null ? Map.of() : live.getModuleData());
            if (patchData.has("intent")) {
                nextData.put("intent", JSON.convertValue(patchData.get("intent"), MAP_TYPE));
            }
            if (patchData.has("headerHidden") && patchData.get("headerHidden").isBoolean()) {
                nextData.put("headerHidden", patchData.get("headerHidden").asBoolean());
            }
        } else {
            nextData = JSON.convertValue(patchData, MAP_TYPE);
        }

        ModuleDocuments.validate(live.getModuleType(), nextData);
        live.setModuleData(nextData);
        live.setVersion(nextVersion(live.getVersion()));
        resumeContentRepository.updateById(live);
        long nextResumeVersion = bumpResumeVersion(resume);

        return new SuggestionApplyVO("UPDATE", nextResumeVersion, live.getId(), live.getVersion(), toVo(live), null);
    }

    private SuggestionApplyVO applyAdd(Resume resume, List<ResumeContent> liveRows, StoredCard card) {
        if (card.moduleType() == null
                || ResumeReadService.resolveModuleType(card.moduleType()) != ModuleTypeEnum.CUSTOM) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "仅允许新增自定义模块");
        }

        List<ResumeContent> nonBasic = liveRows.stream()
                .filter(c -> c.getModuleType() != ModuleTypeEnum.BASIC)
                .toList();
        List<Long> liveOrderIds = nonBasic.stream().map(ResumeContent::getId).toList();
        if (!Objects.equals(CanonicalJsonHasher.hashOrder(liveOrderIds), card.baseHash())) {
            throw new BaseException(ErrorCode.CONFLICT, "简历模块结构已发生变化，该新增建议已过期");
        }

        JsonNode patchData = card.payload().get("moduleData");
        if (patchData == null || !patchData.isObject()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "新增模块内容缺失");
        }
        Map<String, Object> moduleData = JSON.convertValue(patchData, MAP_TYPE);
        ModuleDocuments.validate(ModuleTypeEnum.CUSTOM, moduleData);

        int rawPos = card.payload().path("position").asInt(nonBasic.size());
        int insertIndex = Math.max(0, Math.min(rawPos, nonBasic.size()));

        ResumeContent created = ResumeContent.builder()
                .resumeId(resume.getId())
                .moduleType(ModuleTypeEnum.CUSTOM)
                .moduleData(moduleData)
                .sortOrder((insertIndex + 1) * 10)
                .version(1L)
                .isDeleted((byte) 0)
                .build();
        resumeContentRepository.save(created);

        List<ResumeContent> reordered = new ArrayList<>(nonBasic);
        reordered.add(insertIndex, created);
        for (int i = 0; i < reordered.size(); i++) {
            ResumeContent row = reordered.get(i);
            int expectedOrder = (i + 1) * 10;
            if (!Objects.equals(row.getSortOrder(), expectedOrder)) {
                row.setSortOrder(expectedOrder);
                resumeContentRepository.updateById(row);
            }
        }
        long nextResumeVersion = bumpResumeVersion(resume);

        return new SuggestionApplyVO("ADD", nextResumeVersion, created.getId(), created.getVersion(), toVo(created), null);
    }

    private SuggestionApplyVO applyDelete(Resume resume, List<ResumeContent> liveRows, StoredCard card) {
        ResumeContent live = liveRows.stream()
                .filter(c -> Objects.equals(c.getId(), card.contentId()))
                .findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.CONFLICT, "对应模块已不存在，该建议已过期"));

        if (live.getModuleType() != ModuleTypeEnum.CUSTOM) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "内置标准模块不可删除");
        }
        String liveHash = CanonicalJsonHasher.hashModule(live.getModuleType(), JSON.valueToTree(live.getModuleData()));
        if (!Objects.equals(liveHash, card.baseHash())) {
            throw new BaseException(ErrorCode.CONFLICT, "该模块在你编辑后已发生变化，已拦截本次删除建议");
        }

        live.setIsDeleted((byte) 1);
        live.setVersion(nextVersion(live.getVersion()));
        resumeContentRepository.updateById(live);
        long nextResumeVersion = bumpResumeVersion(resume);

        return new SuggestionApplyVO("DELETE", nextResumeVersion, live.getId(), null, null, null);
    }

    private SuggestionApplyVO applyReorder(Resume resume, List<ResumeContent> liveRows, StoredCard card) {
        List<ResumeContent> nonBasic = liveRows.stream()
                .filter(c -> c.getModuleType() != ModuleTypeEnum.BASIC)
                .toList();
        List<Long> liveOrderIds = nonBasic.stream().map(ResumeContent::getId).toList();
        if (!Objects.equals(CanonicalJsonHasher.hashOrder(liveOrderIds), card.baseHash())) {
            throw new BaseException(ErrorCode.CONFLICT, "简历模块顺序或结构已发生变化，该排序建议已过期");
        }

        JsonNode orderNode = card.payload().path("order");
        if (!orderNode.isArray() || orderNode.size() != liveOrderIds.size()) {
            throw new BaseException(ErrorCode.CONFLICT, "建议顺序与当前模块列表不一致，请重新生成");
        }
        List<Long> targetOrder = new ArrayList<>(orderNode.size());
        for (JsonNode idNode : orderNode) {
            targetOrder.add(Long.parseLong(idNode.asText()));
        }
        Set<Long> expectedSet = new HashSet<>(liveOrderIds);
        if (new HashSet<>(targetOrder).size() != targetOrder.size() || !expectedSet.equals(new HashSet<>(targetOrder))) {
            throw new BaseException(ErrorCode.CONFLICT, "建议顺序与当前模块列表不一致，请重新生成");
        }

        Map<Long, ResumeContent> byId = new HashMap<>();
        nonBasic.forEach(c -> byId.put(c.getId(), c));
        for (int i = 0; i < targetOrder.size(); i++) {
            ResumeContent row = byId.get(targetOrder.get(i));
            row.setSortOrder((i + 1) * 10);
            resumeContentRepository.updateById(row);
        }
        long nextResumeVersion = bumpResumeVersion(resume);

        return new SuggestionApplyVO("REORDER", nextResumeVersion, null, null, null, targetOrder);
    }

    private List<ResumeContent> activeRows(Long resumeId) {
        return resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId)
                .eq(ResumeContent::getIsDeleted, 0)
                .orderByAsc(ResumeContent::getSortOrder)
                .orderByAsc(ResumeContent::getId)
                .list();
    }

    private long bumpResumeVersion(Resume resume) {
        long next = nextVersion(resume.getVersion());
        LocalDateTime now = LocalDateTime.now();
        resume.setVersion(next);
        resume.setUpdateTime(now);
        resume.setLastCompileTime(now);
        resumeRepository.updateById(resume);
        return next;
    }

    private static long nextVersion(Long current) {
        return (current == null ? 1L : current) + 1L;
    }

    private static ContentVO toVo(ResumeContent content) {
        return ContentVO.builder()
                .id(content.getId())
                .moduleType(content.getModuleType().getCode())
                .moduleData(content.getModuleData())
                .sortOrder(content.getSortOrder())
                .version(content.getVersion())
                .build();
    }
}
