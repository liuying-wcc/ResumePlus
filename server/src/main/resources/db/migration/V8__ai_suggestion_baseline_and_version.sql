-- V8: 补齐 AI 建议生成基线（409 过期保护）与正式简历双层乐观锁版本号（跨窗口防覆盖）

DELETE FROM resume_ai_suggestion;

ALTER TABLE resume_ai_suggestion
    ADD COLUMN base_hash CHAR(64) NOT NULL COMMENT '生成建议时目标原文或顺序的规范化 SHA-256 基线' AFTER payload,
    ADD COLUMN base_order JSON NULL COMMENT 'REORDER/ADD 时的原始非 BASIC 模块 ID 顺序' AFTER base_hash;

ALTER TABLE resume
    ADD COLUMN version BIGINT NOT NULL DEFAULT 1 COMMENT '简历跨窗口并发乐观锁版本号' AFTER is_deleted;

ALTER TABLE resume_content
    ADD COLUMN version BIGINT NOT NULL DEFAULT 1 COMMENT '模块正文跨窗口并发乐观锁版本号' AFTER is_deleted;
