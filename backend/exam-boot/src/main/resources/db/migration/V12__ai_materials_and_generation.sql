-- R18 课件版本、分块、索引任务及 R10 出题草稿与资料出处证据（与预留的 R19 学生作答评分证据完全独立）。
CREATE TABLE material (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    active_version_id BIGINT,
    revoked_at DATETIME(3),
    created_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    FOREIGN KEY (course_id) REFERENCES course(id),
    FOREIGN KEY (created_by) REFERENCES sys_user(id),
    INDEX idx_material_course (course_id, revoked_at)
) ENGINE=InnoDB;

CREATE TABLE material_version (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    material_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    file_id BIGINT,
    file_name VARCHAR(200) NOT NULL,
    file_ext VARCHAR(16) NOT NULL,
    sha256 CHAR(64) NOT NULL,
    status ENUM('UPLOADED','INDEXING','READY','FAILED','REVOKED') NOT NULL DEFAULT 'UPLOADED',
    embedding_model VARCHAR(128),
    vector_dim INT,
    chunk_count INT NOT NULL DEFAULT 0,
    error_message VARCHAR(300),
    created_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    indexed_at DATETIME(3),
    UNIQUE KEY uk_material_version (material_id, version_no),
    FOREIGN KEY (material_id) REFERENCES material(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    FOREIGN KEY (file_id) REFERENCES file_resource(id),
    FOREIGN KEY (created_by) REFERENCES sys_user(id),
    INDEX idx_mv_course_status (course_id, status)
) ENGINE=InnoDB;

CREATE TABLE material_chunk (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    material_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    point_id BIGINT,
    seq_no INT NOT NULL,
    location VARCHAR(160) NOT NULL,
    char_offset INT NOT NULL,
    char_length INT NOT NULL,
    content TEXT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    embedding_json MEDIUMTEXT,
    embedding_model VARCHAR(128),
    vector_dim INT,
    deleted_at DATETIME(3),
    UNIQUE KEY uk_chunk_ver_seq (version_id, seq_no),
    FOREIGN KEY (material_id) REFERENCES material(id),
    FOREIGN KEY (version_id) REFERENCES material_version(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    FOREIGN KEY (point_id) REFERENCES knowledge_point(id),
    INDEX idx_chunk_course_ver (course_id, version_id, deleted_at),
    INDEX idx_chunk_point (course_id, point_id, deleted_at)
) ENGINE=InnoDB;

CREATE TABLE index_job (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    material_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    status ENUM('QUEUED','RUNNING','SUCCEEDED','FAILED','STALE') NOT NULL DEFAULT 'QUEUED',
    attempts INT NOT NULL DEFAULT 0,
    error_message VARCHAR(300),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    finished_at DATETIME(3),
    FOREIGN KEY (material_id) REFERENCES material(id),
    FOREIGN KEY (version_id) REFERENCES material_version(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    INDEX idx_job_ver (version_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE ai_generation_draft (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    bank_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    trace_id CHAR(36) NOT NULL,
    model VARCHAR(96) NOT NULL,
    kind VARCHAR(20) NOT NULL,
    difficulty VARCHAR(16) NOT NULL,
    status ENUM('DRAFT','APPROVED','REJECTED') NOT NULL DEFAULT 'DRAFT',
    duplicate_warning BOOLEAN NOT NULL DEFAULT FALSE,
    payload_json MEDIUMTEXT NOT NULL,
    validation_errors_json TEXT,
    question_id BIGINT,
    question_version_id BIGINT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    reviewed_at DATETIME(3),
    reviewed_by BIGINT,
    FOREIGN KEY (course_id) REFERENCES course(id),
    FOREIGN KEY (bank_id) REFERENCES question_bank(id),
    FOREIGN KEY (actor_id) REFERENCES sys_user(id),
    FOREIGN KEY (reviewed_by) REFERENCES sys_user(id),
    INDEX idx_draft_course_status (course_id, status, created_at)
) ENGINE=InnoDB;

-- 题目资料出处证据（R18/R10）。已发布试卷快照引用固化位置与引文摘要，原课件撤权后不破坏历史卷，但详情页重验权限。
CREATE TABLE question_evidence (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    draft_id BIGINT,
    question_id BIGINT,
    question_version_id BIGINT,
    material_id BIGINT NOT NULL,
    material_version_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    location VARCHAR(160) NOT NULL,
    quote_text VARCHAR(600) NOT NULL,
    quote_offset INT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    FOREIGN KEY (draft_id) REFERENCES ai_generation_draft(id),
    FOREIGN KEY (material_id) REFERENCES material(id),
    FOREIGN KEY (material_version_id) REFERENCES material_version(id),
    FOREIGN KEY (chunk_id) REFERENCES material_chunk(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    INDEX idx_qe_draft (draft_id),
    INDEX idx_qe_question (question_id, question_version_id)
) ENGINE=InnoDB;
