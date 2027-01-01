-- 批次 5：本机 AI 模型供应商与加密密钥配置表、唯一全局默认约束，以及 AI 记录表列宽/用量索引升级

CREATE TABLE ai_provider (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '本机所有者 ID',
    provider_code VARCHAR(64) NOT NULL COMMENT '供应商编码（用户内唯一，如 DEEPSEEK / QWEN / GLM / CUSTOM_...）',
    name VARCHAR(80) NOT NULL COMMENT '供应商展示名称',
    builtin TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否内置供应商（1内置不可删，0自定义可删）',
    protocol VARCHAR(32) NOT NULL DEFAULT 'openai_chat' COMMENT '调用协议（统一 openai_chat）',
    base_url VARCHAR(255) NOT NULL COMMENT '接口基地址',
    api_key_ciphertext TEXT NULL COMMENT 'AES-256-GCM 加密后的 API Key 密文，空表示未在库内配置',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '列表排序',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_provider_code (user_id, provider_code),
    KEY ix_ai_provider_user_sort (user_id, sort_order, id),
    CONSTRAINT fk_ai_provider_owner FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT ck_ai_provider_builtin CHECK (builtin IN (0, 1)),
    CONSTRAINT ck_ai_provider_protocol CHECK (protocol IN ('openai_chat'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE ai_model (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '本机所有者 ID',
    provider_id BIGINT NOT NULL COMMENT '所属供应商 ID',
    model_code VARCHAR(64) NOT NULL COMMENT '系统内模型编码（用户内唯一，写入 ai_run/ai_model_call）',
    model_name VARCHAR(100) NOT NULL COMMENT '展示名称',
    model_id VARCHAR(128) NOT NULL COMMENT '上游接口 model 参数',
    builtin TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否内置模型（1内置不可删，0自定义可删）',
    context_limit INT NOT NULL DEFAULT 128000 COMMENT '上下文窗口 Token 上限',
    max_output_tokens INT NOT NULL DEFAULT 8192 COMMENT '单次最大输出预算',
    enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
    is_default TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否全局默认模型',
    active_default_user_id BIGINT GENERATED ALWAYS AS (IF(is_default = 1, user_id, NULL)) STORED,
    last_test_status VARCHAR(20) NOT NULL DEFAULT 'untested' COMMENT '最近一次手动测试状态：untested / passed / failed',
    last_tested_at DATETIME(3) NULL COMMENT '最近一次手动测试时间',
    last_test_error VARCHAR(255) NULL COMMENT '最近一次手动测试失败原因',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '供应商内排序',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_model_code (user_id, model_code),
    UNIQUE KEY uk_ai_model_default (active_default_user_id),
    KEY ix_ai_model_provider_sort (provider_id, sort_order, id),
    KEY ix_ai_model_user_enabled (user_id, enabled, sort_order, id),
    CONSTRAINT fk_ai_model_owner FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_ai_model_provider FOREIGN KEY (provider_id) REFERENCES ai_provider (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_model_builtin CHECK (builtin IN (0, 1)),
    CONSTRAINT ck_ai_model_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT ck_ai_model_default CHECK (is_default IN (0, 1)),
    CONSTRAINT ck_ai_model_test_status CHECK (last_test_status IN ('untested', 'passed', 'failed')),
    CONSTRAINT ck_ai_model_limits CHECK (context_limit > max_output_tokens AND max_output_tokens > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 为既有本机所有者初始化 3 家内置供应商（密钥列置空以无缝兼容已有 .env）
INSERT INTO ai_provider (user_id, provider_code, name, builtin, protocol, base_url, api_key_ciphertext, sort_order)
SELECT u.id, p.provider_code, p.name, 1, 'openai_chat', p.base_url, NULL, p.sort_order
FROM sys_user u
JOIN (
    SELECT 'DEEPSEEK' AS provider_code, 'DeepSeek' AS name, 'https://api.deepseek.com/beta' AS base_url, 10 AS sort_order
    UNION ALL
    SELECT 'QWEN', '通义千问', 'https://dashscope.aliyuncs.com/compatible-mode/v1', 20
    UNION ALL
    SELECT 'GLM', '智谱 GLM', 'https://open.bigmodel.cn/api/paas/v4/', 30
) p
WHERE u.owner_slot = 1 AND u.status = 1 AND u.is_deleted = 0;

-- 为既有本机所有者初始化 8 个内置官方模型（默认全局模型：DS_V41_FLASH）
INSERT INTO ai_model (user_id, provider_id, model_code, model_name, model_id, builtin, context_limit, max_output_tokens, enabled, is_default, sort_order)
SELECT pr.user_id, pr.id, m.model_code, m.model_name, m.model_id, 1, m.context_limit, m.max_output_tokens, 1, m.is_default, m.sort_order
FROM ai_provider pr
JOIN (
    SELECT 'DEEPSEEK' AS provider_code, 'DS_V41_FLASH' AS model_code, 'DeepSeek-V4.1-Flash' AS model_name, 'deepseek-flash' AS model_id, 1000000 AS context_limit, 16384 AS max_output_tokens, 1 AS is_default, 10 AS sort_order
    UNION ALL
    SELECT 'DEEPSEEK', 'DS_V4_PRO', 'DeepSeek-V4-Pro', 'deepseek-v4-pro', 1000000, 16384, 0, 20
    UNION ALL
    SELECT 'QWEN', 'QWEN4_MAX', 'Qwen4-Max', 'qwen4-max', 1000000, 16384, 0, 10
    UNION ALL
    SELECT 'QWEN', 'QWEN38_MAX', 'Qwen3.8-Max', 'qwen3.8-max', 1000000, 16384, 0, 20
    UNION ALL
    SELECT 'QWEN', 'QWEN38_FLASH', 'Qwen3.8-Flash', 'qwen3.8-flash', 1000000, 16384, 0, 30
    UNION ALL
    SELECT 'GLM', 'GLM54', 'GLM-5.4', 'glm-5.4', 1000000, 16384, 0, 10
    UNION ALL
    SELECT 'GLM', 'GLM53', 'GLM-5.3', 'glm-5.3', 1000000, 16384, 0, 20
    UNION ALL
    SELECT 'GLM', 'GLM53_FLASH', 'GLM-5.3-Flash', 'glm-5.3-flash', 1000000, 16384, 0, 30
) m ON m.provider_code = pr.provider_code;

-- 放宽历史 AI 表 model_code 与 provider 列宽以容纳自定义模型/供应商，并补充用量统计索引
ALTER TABLE ai_conversation
    MODIFY COLUMN model_code VARCHAR(64) NOT NULL;

ALTER TABLE ai_run
    MODIFY COLUMN model_code VARCHAR(64) NOT NULL;

ALTER TABLE ai_message
    MODIFY COLUMN provider VARCHAR(64) NULL;

ALTER TABLE ai_model_call
    MODIFY COLUMN provider VARCHAR(64) NULL,
    MODIFY COLUMN model_code VARCHAR(64) NULL,
    ADD INDEX ix_model_call_run_started (run_id, started_at),
    ADD INDEX ix_model_call_started (started_at, run_id);
