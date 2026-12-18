-- 个人卷题仍引用考试时冻结的题目版本。更正只改变本场考试的评分依据。
CREATE TABLE exam_key_correction (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 exam_id BIGINT NOT NULL,
 paper_question_id BIGINT NOT NULL,
 previous_json JSON NOT NULL,
 correct_json JSON NOT NULL,
 partial_credit BOOLEAN NOT NULL,
 reason VARCHAR(500) NOT NULL,
 affected_count INT NOT NULL,
 preview_hash CHAR(64) NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(paper_question_id) REFERENCES paper_question(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 INDEX idx_exam_key_history(exam_id,paper_question_id,id)
) ENGINE=InnoDB;

CREATE TABLE grading_record (
 item_id BIGINT PRIMARY KEY,
 attempt_id BIGINT NOT NULL,
 paper_question_id BIGINT NOT NULL,
 score DECIMAL(10,2),
 status ENUM('PENDING','GRADED') NOT NULL,
 version INT NOT NULL DEFAULT 1,
 comment_text VARCHAR(1000) NOT NULL DEFAULT '',
 graded_by BIGINT,
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 FOREIGN KEY(item_id) REFERENCES attempt_question(id),
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id),
 FOREIGN KEY(paper_question_id) REFERENCES paper_question(id),
 FOREIGN KEY(graded_by) REFERENCES sys_user(id),
 UNIQUE KEY uk_grading_item(attempt_id,paper_question_id),
 INDEX idx_grading_queue(paper_question_id,status,item_id),
 CHECK ((status='PENDING' AND score IS NULL) OR (status='GRADED' AND score IS NOT NULL AND score>=0))
) ENGINE=InnoDB;

CREATE TABLE grading_history (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 item_id BIGINT NOT NULL,
 version INT NOT NULL,
 old_score DECIMAL(10,2),
 new_score DECIMAL(10,2) NOT NULL,
 reason VARCHAR(500) NOT NULL,
 comment_text VARCHAR(1000) NOT NULL,
 graded_by BIGINT NOT NULL,
 correction_id BIGINT,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 FOREIGN KEY(item_id) REFERENCES grading_record(item_id),
 FOREIGN KEY(graded_by) REFERENCES sys_user(id),
 FOREIGN KEY(correction_id) REFERENCES exam_key_correction(id),
 UNIQUE KEY uk_item_revision(item_id,version)
) ENGINE=InnoDB;

CREATE TABLE exam_score (
 attempt_id BIGINT PRIMARY KEY,
 candidate_id BIGINT NOT NULL,
 exam_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 total DECIMAL(12,2) NOT NULL,
 version INT NOT NULL DEFAULT 1,
 graded_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id),
 FOREIGN KEY(candidate_id) REFERENCES exam_candidate(id),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id),
 INDEX idx_results(exam_id,candidate_id,total,attempt_id),
 INDEX idx_my_results(user_id,exam_id),
 CHECK(total>=0)
) ENGINE=InnoDB;

CREATE TABLE exam_score_history (
 attempt_id BIGINT NOT NULL,
 version INT NOT NULL,
 total DECIMAL(12,2) NOT NULL,
 graded_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 PRIMARY KEY(attempt_id,version),
 FOREIGN KEY(attempt_id) REFERENCES exam_attempt(id)
) ENGINE=InnoDB;

-- 相同最高分取较晚作答，末次策略按入场次数取最后一次，异步评分完成的先后顺序不影响结果。
CREATE SQL SECURITY INVOKER VIEW final_score AS
 SELECT attempt_id,candidate_id,exam_id,user_id,total,version,graded_at FROM (
  SELECT s.*,ROW_NUMBER() OVER (PARTITION BY s.candidate_id ORDER BY
    CASE WHEN e.selection='HIGHEST' THEN s.total END DESC,a.attempt_no DESC) AS ranking
  FROM exam_score s JOIN exam_attempt a ON a.id=s.attempt_id JOIN exam e ON e.id=s.exam_id
 ) ranked WHERE ranking=1;

CREATE SQL SECURITY INVOKER VIEW exam_key AS
 SELECT e.id AS exam_id,p.id AS paper_question_id,p.question_version_id,
        IF(c.id IS NULL,v.correct_json,c.correct_json) AS correct_json,
        IF(c.id IS NULL,v.partial_credit,c.partial_credit) AS partial_credit,c.id AS correction_id
 FROM exam e JOIN paper_question p ON e.paper_version_id=p.paper_version_id
 JOIN question_version v ON v.id=p.question_version_id
 LEFT JOIN exam_key_correction c ON c.id=(SELECT MAX(h.id) FROM exam_key_correction h
   WHERE h.exam_id=e.id AND h.paper_question_id=p.id);
