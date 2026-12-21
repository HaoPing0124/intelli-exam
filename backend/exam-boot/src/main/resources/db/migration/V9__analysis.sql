-- 0 表示阅卷期间的临时统计，正式快照与考试公布版本一一对应。
CREATE TABLE exam_statistics (
 exam_id BIGINT NOT NULL,
 results_version INT NOT NULL,
 generation BIGINT NOT NULL DEFAULT 0,
 computed_at DATETIME(3),
 content_json JSON,
 PRIMARY KEY(exam_id,results_version),
 FOREIGN KEY(exam_id) REFERENCES exam(id)
) ENGINE=InnoDB;

-- 同一学生对同一试题版本共用一本笔记。独立来源保留多个场次和公布版本的差异。
CREATE TABLE wrong_question (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 user_id BIGINT NOT NULL,
 question_version_id BIGINT NOT NULL,
 course_id BIGINT NOT NULL,
 note VARCHAR(4000) NOT NULL DEFAULT '',
 mastered BOOLEAN NOT NULL DEFAULT FALSE,
 review_stage INT NOT NULL DEFAULT 0,
 due_at DATETIME(3),
 last_exam_id BIGINT NOT NULL,
 version INT NOT NULL DEFAULT 1,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_wrong_user_version(user_id,question_version_id),
 INDEX idx_wrong_review(user_id,course_id,mastered,due_at),
 FOREIGN KEY(user_id) REFERENCES sys_user(id),
 FOREIGN KEY(question_version_id) REFERENCES question_version(id),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(last_exam_id) REFERENCES exam(id),
 CHECK(review_stage BETWEEN 0 AND 4)
) ENGINE=InnoDB;

CREATE TABLE wrong_source (
 wrong_id BIGINT NOT NULL,
 exam_id BIGINT NOT NULL,
 results_version INT NOT NULL,
 item_id BIGINT NOT NULL,
 score DECIMAL(10,2) NOT NULL,
 points DECIMAL(10,2) NOT NULL,
 PRIMARY KEY(wrong_id,exam_id,results_version),
 UNIQUE KEY uk_wrong_source(exam_id,results_version,item_id),
 FOREIGN KEY(wrong_id) REFERENCES wrong_question(id),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(item_id) REFERENCES attempt_question(id)
) ENGINE=InnoDB;

CREATE TABLE practice_record (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 wrong_id BIGINT NOT NULL,
 exam_id BIGINT NOT NULL,
 results_version INT NOT NULL,
 item_id BIGINT NOT NULL,
 request_key VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 request_hash CHAR(64) NOT NULL,
 selected_json JSON NOT NULL,
 free_text MEDIUMTEXT NOT NULL,
 score DECIMAL(10,2),
 points DECIMAL(10,2) NOT NULL,
 self_rated BOOLEAN NOT NULL DEFAULT FALSE,
 practiced_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_practice_request(wrong_id,request_key),
 INDEX idx_practice_history(wrong_id,id),
 FOREIGN KEY(wrong_id,exam_id,results_version) REFERENCES wrong_source(wrong_id,exam_id,results_version),
 FOREIGN KEY(item_id) REFERENCES attempt_question(id),
 CHECK(score IS NULL OR score BETWEEN 0 AND points)
) ENGINE=InnoDB;
