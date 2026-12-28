-- 批次 4：为私人岗位库补充求职进度状态列、枚举检查约束与筛选索引
ALTER TABLE user_job
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'pending' AFTER notes,
    ADD CONSTRAINT ck_job_status CHECK (status IN ('pending', 'applied', 'interviewing', 'offered', 'rejected')),
    ADD INDEX ix_job_status_list (user_id, archived, status, updated_at, id);
