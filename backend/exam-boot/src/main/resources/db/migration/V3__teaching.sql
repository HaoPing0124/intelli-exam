CREATE TABLE course (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 code VARCHAR(32) NOT NULL UNIQUE,
 name VARCHAR(120) NOT NULL,
 norm_name VARCHAR(120) NOT NULL,
 term VARCHAR(60) NOT NULL DEFAULT '',
 description VARCHAR(2000) NOT NULL DEFAULT '',
 timezone VARCHAR(64) NOT NULL,
 cover VARCHAR(32) NOT NULL DEFAULT 'CAMPUS',
 visibility ENUM('PRIVATE','SHARED','PUBLISHED','ARCHIVED') NOT NULL DEFAULT 'PRIVATE',
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 version INT NOT NULL DEFAULT 0,
 FOREIGN KEY (created_by) REFERENCES sys_user(id),
 INDEX idx_course_lookup(created_by,term,norm_name)
) ENGINE=InnoDB;

CREATE TABLE course_teacher (
 course_id BIGINT NOT NULL,
 teacher_id BIGINT NOT NULL,
 PRIMARY KEY(course_id,teacher_id),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(teacher_id) REFERENCES sys_user(id),
 INDEX idx_teacher_courses(teacher_id,course_id)
) ENGINE=InnoDB;

CREATE TABLE teaching_class (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 name VARCHAR(80) NOT NULL,
 invite_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 invite_enabled BOOLEAN NOT NULL DEFAULT TRUE,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 version INT NOT NULL DEFAULT 0,
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 UNIQUE KEY uk_course_class(course_id,name)
) ENGINE=InnoDB;

-- 原班级归属不变，关联关系单独控制每门课的开放范围。
CREATE TABLE course_class (
 course_id BIGINT NOT NULL,
 class_id BIGINT NOT NULL,
 published BOOLEAN NOT NULL DEFAULT FALSE,
 PRIMARY KEY(course_id,class_id),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(class_id) REFERENCES teaching_class(id)
) ENGINE=InnoDB;

CREATE TABLE class_member (
 class_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 joined_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 PRIMARY KEY(class_id,user_id),
 FOREIGN KEY(class_id) REFERENCES teaching_class(id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id),
 INDEX idx_member_classes(user_id,class_id)
) ENGINE=InnoDB;

CREATE TABLE knowledge_point (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 parent_id BIGINT,
 parent_key BIGINT GENERATED ALWAYS AS (IFNULL(parent_id,0)) STORED,
 name VARCHAR(100) NOT NULL,
 sort_no INT NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 version INT NOT NULL DEFAULT 0,
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(parent_id) REFERENCES knowledge_point(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id),
 UNIQUE KEY uk_sibling(course_id,parent_key,name),
 INDEX idx_knowledge_tree(course_id,parent_id,sort_no)
) ENGINE=InnoDB;

CREATE TABLE question_bank (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 course_id BIGINT NOT NULL,
 name VARCHAR(100) NOT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
 version INT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_bank_name(course_id,name),
 FOREIGN KEY(course_id) REFERENCES course(id),
 FOREIGN KEY(created_by) REFERENCES sys_user(id)
) ENGINE=InnoDB;
