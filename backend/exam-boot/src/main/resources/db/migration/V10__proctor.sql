ALTER TABLE exam ADD COLUMN notice_sequence BIGINT NOT NULL DEFAULT 0;
CREATE TABLE exam_notice (
 exam_id BIGINT NOT NULL,
 sequence_no BIGINT NOT NULL,
 event_type ENUM('NOTICE','CORRECTION','EXTENSION','FORCED') NOT NULL,
 content VARCHAR(1200) NOT NULL,
 policy_version INT NOT NULL,
 target_attempt_id BIGINT,
 paper_question_id BIGINT,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 PRIMARY KEY(exam_id,sequence_no),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(target_attempt_id) REFERENCES exam_attempt(id),
 FOREIGN KEY(paper_question_id) REFERENCES paper_question(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id)
) ENGINE=InnoDB;

CREATE TABLE exam_extension (
 exam_id BIGINT NOT NULL,
 policy_version INT NOT NULL,
 old_end DATETIME(3) NOT NULL,
 new_end DATETIME(3) NOT NULL,
 minutes_added INT NOT NULL,
 affected INT NOT NULL,
 limited INT NOT NULL,
 scope_json JSON NOT NULL,
 reason VARCHAR(300) NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 PRIMARY KEY(exam_id,policy_version),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id)
) ENGINE=InnoDB;

CREATE TABLE attempt_extension (
 exam_id BIGINT NOT NULL,
 policy_version INT NOT NULL,
 attempt_id BIGINT NOT NULL,
 old_deadline DATETIME(3) NOT NULL,
 new_deadline DATETIME(3) NOT NULL,
 old_extra INT NOT NULL,
 new_extra INT NOT NULL,
 PRIMARY KEY(exam_id,policy_version,attempt_id),
 FOREIGN KEY(exam_id,policy_version) REFERENCES exam_extension(exam_id,policy_version),
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id)
) ENGINE=InnoDB;

CREATE INDEX idx_consumed_event ON processed_event(event_id);
