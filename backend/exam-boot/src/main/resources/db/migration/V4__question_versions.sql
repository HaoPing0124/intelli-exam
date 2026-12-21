CREATE TABLE file_resource (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 object_key VARCHAR(240) NOT NULL UNIQUE,
 original_name VARCHAR(200) NOT NULL,
 mime_type VARCHAR(100) NOT NULL,
 bytes_size BIGINT NOT NULL,
 sha256 CHAR(64) NOT NULL,
 purpose ENUM('IMAGE','MATERIAL') NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 removed_at DATETIME(3),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 INDEX idx_file_course(course_id,sha256)
) ENGINE=InnoDB;

CREATE TABLE question (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 bank_id BIGINT NOT NULL,
 external_no VARCHAR(80),
 latest_version INT NOT NULL,
 archived BOOLEAN NOT NULL DEFAULT FALSE,
 exposure INT NOT NULL DEFAULT 0,
 last_used_at DATETIME(3),
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_external(bank_id,external_no),
 FOREIGN KEY(bank_id) REFERENCES question_bank(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 INDEX idx_bank_active(bank_id,archived,id)
) ENGINE=InnoDB;

CREATE TABLE question_version (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 question_id BIGINT NOT NULL,
 version INT NOT NULL,
 kind ENUM('SINGLE','MULTIPLE','TRUE_FALSE','SHORT','FILL') NOT NULL,
 stem TEXT NOT NULL,
 stem_hash CHAR(64) NOT NULL,
 difficulty ENUM('EASY','MEDIUM','HARD') NOT NULL,
 points DECIMAL(10,2) NOT NULL,
 correct_json JSON NOT NULL,
 reference_text TEXT NOT NULL,
 explanation TEXT NOT NULL,
 partial_credit BOOLEAN NOT NULL,
 rubric_json JSON NOT NULL,
 source VARCHAR(500) NOT NULL,
 review_status ENUM('PENDING','APPROVED','REJECTED') NOT NULL DEFAULT 'PENDING',
 reviewed_by BIGINT,
 review_note VARCHAR(500),
 reviewed_at DATETIME(3),
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_edition(question_id,version),
 INDEX idx_inventory(review_status,kind,difficulty,question_id),
 INDEX idx_stem(stem_hash),
 FOREIGN KEY(question_id) REFERENCES question(id),
 FOREIGN KEY(reviewed_by) REFERENCES sys_user(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 CHECK (points>0)
) ENGINE=InnoDB;

CREATE TABLE question_option (
 question_version_id BIGINT NOT NULL,
 option_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 content VARCHAR(3000) NOT NULL,
 sort_no INT NOT NULL,
 PRIMARY KEY(question_version_id,option_id),
 FOREIGN KEY(question_version_id) REFERENCES question_version(id),
 UNIQUE KEY uk_position(question_version_id,sort_no)
) ENGINE=InnoDB;

CREATE TABLE question_knowledge (
 question_version_id BIGINT NOT NULL,
 point_id BIGINT NOT NULL,
 point_path VARCHAR(2048) NOT NULL,
 PRIMARY KEY(question_version_id,point_id),
 INDEX idx_tag(point_id,question_version_id),
 FOREIGN KEY(question_version_id) REFERENCES question_version(id),
 FOREIGN KEY(point_id) REFERENCES knowledge_point(id)
) ENGINE=InnoDB;

CREATE TABLE question_attachment (
 question_version_id BIGINT NOT NULL,
 file_id BIGINT NOT NULL,
 PRIMARY KEY(question_version_id,file_id),
 FOREIGN KEY(question_version_id) REFERENCES question_version(id),
 FOREIGN KEY(file_id) REFERENCES file_resource(id)
) ENGINE=InnoDB;

CREATE TABLE import_batch (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 bank_id BIGINT NOT NULL,
 input_hash CHAR(64) NOT NULL,
 preview_json JSON NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 confirmed_at DATETIME(3),
 receipt_json JSON,
 FOREIGN KEY(bank_id) REFERENCES question_bank(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 UNIQUE KEY uk_batch(bank_id,created_by,input_hash)
) ENGINE=InnoDB;
