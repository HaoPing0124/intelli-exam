CREATE TABLE exam_attempt (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 exam_id BIGINT NOT NULL,
 candidate_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 attempt_no INT NOT NULL,
 status ENUM('IN_PROGRESS','SUBMITTED','MANUAL','GRADED') NOT NULL DEFAULT 'IN_PROGRESS',
 started_at DATETIME(3) NOT NULL,
 deadline_at DATETIME(3) NOT NULL,
 deadline_version INT NOT NULL DEFAULT 1,
 extra_minutes INT NOT NULL DEFAULT 0,
 submitted_at DATETIME(3),
 reason ENUM('ACTIVE','TIMEOUT','FORCED'),
 generation INT NOT NULL DEFAULT 1,
 lease_sid VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 device_hash CHAR(64) NOT NULL,
 seen_at DATETIME(3) NOT NULL,
 switch_count INT NOT NULL DEFAULT 0,
 last_switch_at DATETIME(3),
 answered_count INT NOT NULL DEFAULT 0,
 grade_version INT NOT NULL DEFAULT 1,
 UNIQUE KEY uk_attempt_number(candidate_id,attempt_no),
 INDEX idx_due(status,deadline_at,id),
 INDEX idx_exam_attempt(exam_id,status,id),
 INDEX idx_user_attempt(user_id,exam_id,id),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(candidate_id) REFERENCES exam_candidate(id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id),
 CHECK(deadline_at>started_at AND answered_count>=0)
) ENGINE=InnoDB;

CREATE TABLE attempt_question (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 attempt_id BIGINT NOT NULL,
 paper_question_id BIGINT NOT NULL,
 sort_no INT NOT NULL,
 option_order_json JSON NOT NULL,
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id),
 FOREIGN KEY(paper_question_id) REFERENCES paper_question(id),
 UNIQUE KEY uk_attempt_item(attempt_id,paper_question_id),
 UNIQUE KEY uk_attempt_sort(attempt_id,sort_no)
) ENGINE=InnoDB;

CREATE TABLE exam_answer (
 item_id BIGINT PRIMARY KEY,
 selected_json JSON NOT NULL,
 free_text MEDIUMTEXT NOT NULL,
 marked BOOLEAN NOT NULL DEFAULT FALSE,
 answered BOOLEAN NOT NULL,
 version INT NOT NULL,
 request_id VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 request_hash CHAR(64) NOT NULL,
 saved_at DATETIME(3) NOT NULL,
 FOREIGN KEY(item_id) REFERENCES attempt_question(id)
) ENGINE=InnoDB;

CREATE TABLE exam_event (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 attempt_id BIGINT NOT NULL,
 kind VARCHAR(40) NOT NULL,
 reason VARCHAR(500) NOT NULL,
 occurred_at DATETIME(3) NOT NULL,
 generation INT NOT NULL,
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id),
 INDEX idx_attempt_event(attempt_id,occurred_at,id)
) ENGINE=InnoDB;

CREATE TABLE submission_receipt (
 attempt_id BIGINT PRIMARY KEY,
 receipt_no CHAR(36) NOT NULL UNIQUE,
 request_key VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 submitted_at DATETIME(3) NOT NULL,
 reason ENUM('ACTIVE','TIMEOUT','FORCED') NOT NULL,
 answered_count INT NOT NULL,
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id)
) ENGINE=InnoDB;

CREATE TABLE outbox_event (
 event_id CHAR(36) CHARACTER SET ascii PRIMARY KEY,
 aggregate_id BIGINT NOT NULL,
 version INT NOT NULL,
 topic VARCHAR(80) NOT NULL,
 occurred_at DATETIME(3) NOT NULL,
 trace_id VARCHAR(64) NOT NULL,
 status ENUM('PENDING','SENDING','SENT','DEAD') NOT NULL DEFAULT 'PENDING',
 tries INT NOT NULL DEFAULT 0,
 next_at DATETIME(3) NOT NULL,
 sent_at DATETIME(3),
 lease_id CHAR(36),
 last_error VARCHAR(500),
 UNIQUE KEY uk_outbox_business(topic,aggregate_id,version),
 INDEX idx_event_pending(status,next_at,event_id)
) ENGINE=InnoDB;

CREATE TABLE processed_event (
 consumer VARCHAR(60) NOT NULL,
 event_id CHAR(36) CHARACTER SET ascii NOT NULL,
 aggregate_id BIGINT NOT NULL,
 version INT NOT NULL,
 processed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 PRIMARY KEY(consumer,event_id),
 UNIQUE KEY uk_processed_business(consumer,aggregate_id,version)
) ENGINE=InnoDB;
