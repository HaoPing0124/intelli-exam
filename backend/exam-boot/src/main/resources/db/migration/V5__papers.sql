CREATE TABLE paper (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 latest_version INT NOT NULL,
 archived BOOLEAN NOT NULL DEFAULT FALSE,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 INDEX idx_course_paper(course_id,archived,id)
) ENGINE=InnoDB;

CREATE TABLE paper_version (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 paper_id BIGINT NOT NULL,
 version INT NOT NULL,
 title VARCHAR(160) NOT NULL,
 minutes INT NOT NULL,
 question_count INT NOT NULL,
 total DECIMAL(12,2) NOT NULL,
 state ENUM('DRAFT','PUBLISHED') NOT NULL DEFAULT 'DRAFT',
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 published_at DATETIME(3),
 published_by BIGINT,
 source_version_id BIGINT,
 UNIQUE KEY uk_paper_version(paper_id,version),
 FOREIGN KEY(paper_id) REFERENCES paper(id),
 FOREIGN KEY(source_version_id) REFERENCES paper_version(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 FOREIGN KEY(published_by) REFERENCES sys_user(id),
 CHECK(total>0 AND minutes>0 AND question_count>0)
) ENGINE=InnoDB;

CREATE TABLE paper_section (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 paper_version_id BIGINT NOT NULL,
 title VARCHAR(160) NOT NULL,
 sort_no INT NOT NULL,
 FOREIGN KEY(paper_version_id) REFERENCES paper_version(id),
 UNIQUE KEY uk_section_order(paper_version_id,sort_no),
 UNIQUE KEY uk_section_pair(paper_version_id,id)
) ENGINE=InnoDB;

CREATE TABLE paper_question (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 paper_version_id BIGINT NOT NULL,
 section_id BIGINT NOT NULL,
 question_version_id BIGINT NOT NULL,
 question_id BIGINT NOT NULL,
 sort_no INT NOT NULL,
 points DECIMAL(10,2) NOT NULL,
 credit_point_id BIGINT,
 FOREIGN KEY(paper_version_id,section_id) REFERENCES paper_section(paper_version_id,id),
 FOREIGN KEY(question_version_id) REFERENCES question_version(id),
 FOREIGN KEY(question_id) REFERENCES question(id),
 FOREIGN KEY(credit_point_id) REFERENCES knowledge_point(id),
 UNIQUE KEY uk_in_paper(paper_version_id,question_id),
 UNIQUE KEY uk_in_section(section_id,sort_no),
 CHECK(points>0)
) ENGINE=InnoDB;

CREATE TABLE paper_rule (
 paper_version_id BIGINT PRIMARY KEY,
 algorithm VARCHAR(80) NOT NULL,
 seed BIGINT NOT NULL,
 rule_json JSON NOT NULL,
 candidates_json JSON NOT NULL,
 report_json JSON NOT NULL,
 compared_version_id BIGINT,
 FOREIGN KEY(paper_version_id) REFERENCES paper_version(id),
 FOREIGN KEY(compared_version_id) REFERENCES paper_version(id)
) ENGINE=InnoDB;
