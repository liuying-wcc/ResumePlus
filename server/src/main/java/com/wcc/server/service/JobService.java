package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.enums.JobStatusEnum;
import com.wcc.pojo.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 私人岗位库服务（管理岗位 CRUD、查重、五态求职进度、归档与简历关联）。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobService {

    private final JdbcTemplate db;
    private final ResumeReadService reads;
    private final WriteIdempotencyService idempotency;

    private static final String SUMMARY =
            "id, company, title, department, city, salary, source, url, status, archived, updated_at updateTime";
    private static final String OWN = " FROM user_job WHERE user_id = ? AND id = ?";
    private static final String ACTIVE_RESUME = " FROM resume WHERE user_id = ? AND is_deleted = 0";

    public record Draft(String company, String title, String department, String city, String salary,
                        String source, String url, String description, String notes) {
        private static String field(String text, int max) {
            String s = text == null ? "" : text.strip();
            if (s.length() > max) throw invalid("输入超过 " + max + " 字符");
            return s;
        }

        public Draft {
            company = field(company, 150);
            title = field(title, 150);
            department = field(department, 150);
            city = field(city, 100);
            salary = field(salary, 100);
            source = field(source, 100);
            url = field(url, 2048);
            description = field(description, 100000);
            notes = field(notes, 10000);
            if (!url.isEmpty()) {
                try {
                    URI uri = URI.create(url);
                    if (uri.getHost() == null || uri.getUserInfo() != null
                            || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
                        throw new IllegalArgumentException();
                    }
                } catch (IllegalArgumentException e) {
                    throw invalid("请填写有效的 HTTP 或 HTTPS 链接");
                }
            }
        }

        List<String> missing() {
            List<String> fields = new ArrayList<>();
            if (company.isEmpty()) fields.add("company");
            if (title.isEmpty()) fields.add("title");
            return fields;
        }
    }

    public record Binding(Long jobId, Long previousJobId) {
    }

    static BaseException invalid(String message) {
        return new BaseException(ErrorCode.INVALID_ARGUMENT, message);
    }

    private Map<String, Object> normalizeRow(Map<String, Object> raw) {
        Map<String, Object> row = new LinkedHashMap<>(raw);
        Object archived = row.get("archived");
        if (archived instanceof Number num) {
            row.put("archived", num.intValue() != 0);
        }
        Object sameUrl = row.get("sameUrl");
        if (sameUrl instanceof Number num) {
            row.put("sameUrl", num.intValue() != 0);
        }
        Object updateTime = row.get("updateTime");
        if (updateTime instanceof Timestamp ts) {
            row.put("updateTime", ts.toLocalDateTime());
        }
        return row;
    }

    public PageResult<Map<String, Object>> list(long uid, String q, String status, boolean archived, int page, int size) {
        String keyword = q == null ? "" : q.strip();
        String normalizedStatus = status == null ? "" : status.strip();
        if (page < 1 || size < 1 || size > 100 || keyword.length() > 200) {
            throw invalid("分页或搜索参数不正确");
        }
        if (!normalizedStatus.isEmpty() && !JobStatusEnum.isValid(normalizedStatus)) {
            throw invalid("不支持的求职进度状态");
        }

        StringBuilder where = new StringBuilder(" FROM user_job j WHERE j.user_id = ? AND j.archived = ?");
        List<Object> params = new ArrayList<>();
        params.add(uid);
        params.add(archived ? 1 : 0);

        if (!normalizedStatus.isEmpty()) {
            where.append(" AND j.status = ?");
            params.add(normalizedStatus);
        }
        if (!keyword.isEmpty()) {
            where.append(" AND LOCATE(?, CONCAT_WS(' ', j.company, j.title, j.department, j.city, j.description)) > 0");
            params.add(keyword);
        }

        Long totalObj = db.queryForObject("SELECT COUNT(*)" + where, Long.class, params.toArray());
        long total = totalObj == null ? 0L : totalObj;

        List<Object> listParams = new ArrayList<>(params);
        listParams.add(size);
        listParams.add((page - 1L) * size);

        String sql = "SELECT " + SUMMARY
                + ", (SELECT COUNT(*) FROM resume r WHERE r.user_id = j.user_id AND r.job_id = j.id AND r.is_deleted = 0) resumeCount"
                + where + " ORDER BY j.updated_at DESC, j.id DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> records = db.queryForList(sql, listParams.toArray())
                .stream()
                .map(this::normalizeRow)
                .toList();

        return PageResult.<Map<String, Object>>builder()
                .records(records)
                .total(total)
                .page(page)
                .pageSize(size)
                .build();
    }

    public Map<String, Object> detail(long uid, long id) {
        var rows = db.queryForList("SELECT " + SUMMARY + ", description, notes" + OWN, uid, id);
        if (rows.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND, "岗位不存在");
        Map<String, Object> item = normalizeRow(rows.get(0));
        List<Map<String, Object>> linked = db.queryForList(
                        "SELECT id, title, update_time updateTime" + ACTIVE_RESUME
                                + " AND job_id = ? ORDER BY update_time DESC, id DESC",
                        uid, id)
                .stream()
                .map(this::normalizeRow)
                .toList();
        item.put("resumes", linked);
        return item;
    }

    public Map<String, Object> choices(long uid) {
        List<Map<String, Object>> jobList = db.queryForList(
                        "SELECT id, company, title, department, status, archived, updated_at updateTime "
                                + "FROM user_job WHERE user_id = ? ORDER BY updated_at DESC, id DESC",
                        uid)
                .stream()
                .map(this::normalizeRow)
                .toList();
        List<Map<String, Object>> resumeList = db.queryForList(
                        "SELECT id, title, job_id jobId, update_time updateTime" + ACTIVE_RESUME
                                + " ORDER BY update_time DESC, id DESC",
                        uid)
                .stream()
                .map(this::normalizeRow)
                .toList();
        return Map.of("jobs", jobList, "resumes", resumeList);
    }

    public Map<String, Object> preview(long uid, Draft draft) {
        // 保留链接查询参数（部分招聘平台靠 query 参数区分职位），仅剥离 #fragment 后精确比对。
        List<Map<String, Object>> rawMatches = db.queryForList("""
                SELECT id, company, title, department, city, status, archived, url,
                  (? <> '' AND BINARY SUBSTRING_INDEX(url, '#', 1) = BINARY SUBSTRING_INDEX(?, '#', 1)) sameUrl,
                  (? <> '' AND ? <> '' AND company = ? AND title = ?) sameCompanyTitle
                FROM user_job WHERE user_id = ? AND (
                  (? <> '' AND BINARY SUBSTRING_INDEX(url, '#', 1) = BINARY SUBSTRING_INDEX(?, '#', 1))
                  OR (? <> '' AND ? <> '' AND company = ? AND title = ?)
                  OR (? <> '' AND description = ?)
                )
                ORDER BY sameUrl DESC, sameCompanyTitle DESC, updated_at DESC LIMIT 30
                """,
                draft.url, draft.url,
                draft.company, draft.title, draft.company, draft.title,
                uid,
                draft.url, draft.url,
                draft.company, draft.title, draft.company, draft.title,
                draft.description, draft.description);

        List<Map<String, Object>> matches = rawMatches.stream().map(raw -> {
            Map<String, Object> row = normalizeRow(raw);
            boolean sameUrl = Boolean.TRUE.equals(row.get("sameUrl"));
            boolean sameCompanyTitle = raw.get("sameCompanyTitle") instanceof Number n && n.intValue() != 0;
            row.remove("sameCompanyTitle");
            row.put("matchReason", sameUrl ? "相同链接" : sameCompanyTitle ? "同公司同岗位" : "相同职位说明");
            return row;
        }).toList();

        return Map.of("draft", draft, "missing", draft.missing(), "matches", matches);
    }

    /** 锁定指定岗位，供本服务及简历建稿/复制复用，保持 user_job → resume 统一加锁顺序。 */
    public void lockJob(long uid, long id, boolean requireActive) {
        var states = db.queryForList("SELECT archived" + OWN + " FOR UPDATE", Integer.class, uid, id);
        if (states.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND, "岗位不存在");
        if (requireActive && states.get(0) != 0) throw invalid("请先恢复已归档岗位");
    }

    @Transactional
    public long save(long uid, Long id, String key, Draft d) {
        if (!d.missing().isEmpty()) throw invalid("公司和岗位名称必填");
        if (id != null) {
            lockJob(uid, id, true);
            db.update("""
                    UPDATE user_job SET company = ?, title = ?, department = ?, city = ?,
                      salary = ?, source = ?, url = ?, description = ?, notes = ?
                    WHERE user_id = ? AND id = ?
                    """, d.company, d.title, d.department, d.city, d.salary, d.source, d.url, d.description, d.notes, uid, id);
            return id;
        }
        return idempotency.execute(uid, key, List.of("job", d), () -> {
            db.update("""
                    INSERT INTO user_job(user_id, company, title, department, city, salary, source, url, description, notes, status)
                    VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, uid, d.company, d.title, d.department, d.city, d.salary, d.source, d.url, d.description, d.notes,
                    JobStatusEnum.PENDING.getValue());
            Long inserted = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            if (inserted == null) throw new IllegalStateException("岗位插入后未获取到主键");
            return inserted;
        });
    }

    @Transactional
    public void updateStatus(long uid, long id, String status) {
        String normalized = status == null ? "" : status.strip();
        if (!JobStatusEnum.isValid(normalized)) {
            throw invalid("不支持的求职进度状态");
        }
        lockJob(uid, id, true);
        db.update("UPDATE user_job SET status = ? WHERE user_id = ? AND id = ?", normalized, uid, id);
    }

    @Transactional
    public void archive(long uid, long id, boolean archive) {
        lockJob(uid, id, false);
        db.update("UPDATE user_job SET archived = ? WHERE user_id = ? AND id = ?", archive ? 1 : 0, uid, id);
    }

    @Transactional
    public void bind(long uid, long rid, Binding b) {
        if (b == null) throw invalid("绑定参数不能为空");
        // 统一加锁顺序：先锁 user_job（若非空），再校验写入权限并锁 resume，避免与建稿/复制并发死锁。
        if (b.jobId != null) {
            lockJob(uid, b.jobId, true);
        }
        reads.writable(rid, uid);
        List<Long> existing = db.queryForList("SELECT job_id" + ACTIVE_RESUME + " AND id = ? FOR UPDATE", Long.class, uid, rid);
        if (existing.isEmpty()) throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        if (Objects.equals(existing.get(0), b.jobId)) return;
        if (!Objects.equals(existing.get(0), b.previousJobId)) {
            throw new BaseException(ErrorCode.CONFLICT, "该简历关联状态已变化，请刷新后重试");
        }
        db.update("UPDATE resume SET job_id = ? WHERE user_id = ? AND id = ?", b.jobId, uid, rid);
    }
}
