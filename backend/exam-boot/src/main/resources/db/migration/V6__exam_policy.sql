CREATE TABLE exam (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 paper_version_id BIGINT NOT NULL,
 title VARCHAR(120) NOT NULL,
 timezone VARCHAR(64) NOT NULL,
 status ENUM('DRAFT','SCHEDULED','ACTIVE','ENDED','GRADING','READY','PUBLISHED','ARCHIVED','CANCELLED') NOT NULL DEFAULT 'DRAFT',
 starts_at DATETIME(3) NOT NULL,
 ends_at DATETIME(3) NOT NULL,
 minutes INT NOT NULL,
 late_minutes INT,
 min_submit_minutes INT NOT NULL DEFAULT 0,
 pass_score DECIMAL(12,2) NOT NULL,
 full_score DECIMAL(12,2) NOT NULL,
 max_attempts INT NOT NULL,
 selection ENUM('HIGHEST','LAST') NOT NULL,
 shuffle_questions BOOLEAN NOT NULL,
 shuffle_options BOOLEAN NOT NULL,
 switch_policy ENUM('WARN','FORCE') NOT NULL,
 switch_limit INT,
 allow_force BOOLEAN NOT NULL,
 scores_at DATETIME(3),
 answers_at DATETIME(3),
 instructions VARCHAR(2000) NOT NULL,
 policy_version INT NOT NULL DEFAULT 1,
 published_at DATETIME(3),
 cancelled_reason VARCHAR(300),
 results_at DATETIME(3),
 results_version INT NOT NULL DEFAULT 0,
 candidate_count INT NOT NULL DEFAULT 0,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(paper_version_id) REFERENCES paper_version(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 INDEX idx_exam_window(status,starts_at,id),
 INDEX idx_exam_finish(status,ends_at,id),
 INDEX idx_exam_course(course_id,id),
 CHECK(ends_at>starts_at AND minutes>0 AND max_attempts>=1 AND pass_score>=0 AND pass_score<=full_score)
) ENGINE=InnoDB;

CREATE TABLE exam_class (
 exam_id BIGINT NOT NULL,
 class_id BIGINT NOT NULL,
 class_name VARCHAR(80) NOT NULL,
 PRIMARY KEY(exam_id,class_id),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(class_id) REFERENCES teaching_class(id)
) ENGINE=InnoDB;

CREATE TABLE exam_candidate (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 exam_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 display_name VARCHAR(60) NOT NULL,
 account VARCHAR(60) NOT NULL,
 student_no VARCHAR(40),
 enabled BOOLEAN NOT NULL DEFAULT TRUE,
 status ENUM('NOT_ENTERED','ABSENT','IN_PROGRESS','SUBMITTED','MANUAL','GRADED') NOT NULL DEFAULT 'NOT_ENTERED',
 attempts_used INT NOT NULL DEFAULT 0,
 version INT NOT NULL DEFAULT 1,
 UNIQUE KEY uk_exam_student(exam_id,user_id),
 INDEX idx_student_exam(user_id,exam_id),
 INDEX idx_roster(exam_id,status,id),
 FOREIGN KEY(exam_id) REFERENCES exam(id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB;

CREATE TABLE exam_candidate_class (
 candidate_id BIGINT NOT NULL,
 exam_id BIGINT NOT NULL,
 class_id BIGINT NOT NULL,
 PRIMARY KEY(candidate_id,class_id),
 FOREIGN KEY(candidate_id) REFERENCES exam_candidate(id),
 FOREIGN KEY(exam_id,class_id) REFERENCES exam_class(exam_id,class_id),
 INDEX idx_class_roster(exam_id,class_id,candidate_id)
) ENGINE=InnoDB;
