CREATE TABLE user_job (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL,
 company VARCHAR(150) NOT NULL,
 title VARCHAR(150) NOT NULL,
 department VARCHAR(150) NOT NULL DEFAULT '',
 city VARCHAR(100) NOT NULL DEFAULT '',
 salary VARCHAR(100) NOT NULL DEFAULT '',
 source VARCHAR(100) NOT NULL DEFAULT '',
 url VARCHAR(2048) NOT NULL DEFAULT '',
 description MEDIUMTEXT NOT NULL,
 notes TEXT NOT NULL,
 archived TINYINT NOT NULL DEFAULT 0,
 created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_job_owner (user_id,id),
 INDEX ix_job_list (user_id,archived,updated_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE write_request (
 user_id BIGINT NOT NULL,
 request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 fingerprint CHAR(64) NOT NULL,
 result_id BIGINT NOT NULL,
 created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(user_id,request_id)
) ENGINE=InnoDB;

ALTER TABLE resume ADD COLUMN job_id BIGINT NULL,
 ADD INDEX ix_resume_job(user_id,job_id,is_deleted),
 ADD CONSTRAINT fk_resume_job FOREIGN KEY(user_id,job_id) REFERENCES user_job(user_id,id);
