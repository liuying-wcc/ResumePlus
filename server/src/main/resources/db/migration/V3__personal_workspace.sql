-- Destructive V2 upgrade. Stop writers, archive the entire schema and verify
-- the restore first. Only the designated owner's resumes remain online.
SET @owner_id = (SELECT id FROM sys_user
                 WHERE owner_slot = 1 AND status = 1 AND is_deleted = 0);
CREATE TEMPORARY TABLE workspace_guard (
    valid TINYINT NOT NULL CHECK (valid = 1)
);
INSERT INTO workspace_guard
SELECT @owner_id IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM resume WHERE user_id IS NULL)
   AND NOT EXISTS (SELECT 1 FROM resume_content c LEFT JOIN resume r ON r.id=c.resume_id
                   WHERE r.id IS NULL AND c.is_deleted=0)
   AND NOT EXISTS (SELECT 1 FROM user_job WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM write_request WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM ai_conversation WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM ai_run WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM ai_message WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM resume_ai_conversation WHERE user_id <> @owner_id)
   AND NOT EXISTS (SELECT 1 FROM resume_ai_suggestion WHERE user_id <> @owner_id);
DROP TEMPORARY TABLE workspace_guard;

START TRANSACTION;
DELETE c FROM resume_content c LEFT JOIN resume r ON r.id=c.resume_id
WHERE r.id IS NULL OR r.user_id <> @owner_id;
DELETE FROM resume WHERE user_id <> @owner_id;
DELETE FROM sys_user WHERE id <> @owner_id;
DELETE FROM sys_dictionary WHERE type NOT IN ('degree','study_type');
COMMIT;

ALTER TABLE sys_user DROP CHECK ck_owner_slot,
    DROP COLUMN user_type, DROP COLUMN create_user, DROP COLUMN update_user,
    MODIFY user_name VARCHAR(50) NOT NULL,
    MODIFY owner_slot TINYINT NOT NULL,
    ADD CONSTRAINT ck_single_owner CHECK (owner_slot = 1);
ALTER TABLE sys_dictionary
    ADD CONSTRAINT ck_education_option CHECK (type IN ('degree','study_type'));
ALTER TABLE template DROP COLUMN create_user, DROP COLUMN update_user;
ALTER TABLE user_job
    ADD CONSTRAINT fk_job_owner FOREIGN KEY (user_id) REFERENCES sys_user(id),
    ADD CONSTRAINT ck_job_archived CHECK (archived IN (0,1));
ALTER TABLE write_request
    ADD CONSTRAINT fk_request_owner FOREIGN KEY (user_id) REFERENCES sys_user(id);

-- Preserve free-text intent, language and style. Education and employment
-- details live in module JSON. Preserve current_title as independent text.
ALTER TABLE resume DROP FOREIGN KEY fk_resume_job;
ALTER TABLE resume
    DROP COLUMN privacy_setting_id, DROP COLUMN highest_edu, DROP COLUMN college_name,
    DROP COLUMN work_years,
    DROP COLUMN create_user, DROP COLUMN update_user,
    MODIFY user_id BIGINT NOT NULL,
    MODIFY target_job VARCHAR(50) COMMENT '求职意向',
    ADD CONSTRAINT fk_resume_owner FOREIGN KEY (user_id) REFERENCES sys_user(id),
    ADD CONSTRAINT fk_resume_job FOREIGN KEY (user_id,job_id) REFERENCES user_job(user_id,id),
    ADD CONSTRAINT fk_resume_template FOREIGN KEY (template_id) REFERENCES template(id);
ALTER TABLE resume_content
    MODIFY resume_id BIGINT NOT NULL,
    MODIFY module_type INT NOT NULL COMMENT '正式简历模块类型',
    ADD CONSTRAINT fk_content_resume FOREIGN KEY (resume_id) REFERENCES resume(id);

CREATE TABLE profile_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    item_type VARCHAR(32) NOT NULL COMMENT '素材类别，如实习、项目或证书',
    item_data JSON NOT NULL COMMENT '独立素材内容，项目含可选亮点',
    source_type VARCHAR(32) NOT NULL COMMENT '手录、简历提取或本机项目',
    source_detail JSON NULL COMMENT '来源定位及依据，不随正文复制',
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    INDEX ix_profile_order(user_id,item_type,sort_order,id),
    CONSTRAINT fk_profile_owner FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ix_message_display already starts with conversation_id.
ALTER TABLE ai_message DROP INDEX ix_ai_message_conversation_id;

DROP TABLE IF EXISTS interview, application_snapshot, application, job, recruiter,
    privacy_blacklist, company, applicant, sys_admin, msg_inbox, msg_notice,
    diagnosis, resume_privacy, resume_share, cli_credential, sys_oper_log,
    resume_content_before_independent_modules;
