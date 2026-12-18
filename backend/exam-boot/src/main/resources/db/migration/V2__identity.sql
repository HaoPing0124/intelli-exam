CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  account VARCHAR(60) NOT NULL UNIQUE,
  student_no VARCHAR(40) UNIQUE,
  display_name VARCHAR(60) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  auth_version INT NOT NULL DEFAULT 1,
  created_by BIGINT,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  version INT NOT NULL DEFAULT 0
) ENGINE=InnoDB;

CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(60) NOT NULL UNIQUE,
  kind ENUM('ADMIN','TEACHER','STUDENT') NOT NULL,
  builtin BOOLEAN NOT NULL DEFAULT FALSE,
  version INT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB;

CREATE TABLE sys_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(60) NOT NULL UNIQUE,
  kind ENUM('ADMIN','TEACHER','STUDENT') NOT NULL,
  name VARCHAR(40) NOT NULL,
  route VARCHAR(100),
  sort_no INT NOT NULL DEFAULT 0,
  visible BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  FOREIGN KEY (role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB;

CREATE TABLE sys_role_permission (
  role_id BIGINT NOT NULL,
  permission_id BIGINT NOT NULL,
  PRIMARY KEY (role_id,permission_id),
  FOREIGN KEY (role_id) REFERENCES sys_role(id),
  FOREIGN KEY (permission_id) REFERENCES sys_permission(id)
) ENGINE=InnoDB;

CREATE TABLE auth_session (
  sid CHAR(36) PRIMARY KEY,
  user_id BIGINT NOT NULL,
  auth_version INT NOT NULL,
  refresh_hash CHAR(64) NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  revoked_at DATETIME(3),
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  INDEX idx_session_user (user_id, revoked_at),
  INDEX idx_session_expires (expires_at)
) ENGINE=InnoDB;

CREATE TABLE sys_login_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT,
  account_hash CHAR(64) NOT NULL,
  source_hash CHAR(64) NOT NULL,
  success BOOLEAN NOT NULL,
  trace_id CHAR(36) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  INDEX idx_login_user (user_id,created_at),
  INDEX idx_login_time (created_at)
) ENGINE=InnoDB;

CREATE TABLE sys_operation_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  operator_id BIGINT NOT NULL,
  action VARCHAR(80) NOT NULL,
  target VARCHAR(100) NOT NULL,
  details VARCHAR(2000) NOT NULL,
  trace_id CHAR(36) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  INDEX idx_op_user (operator_id,created_at),
  INDEX idx_op_time (created_at)
) ENGINE=InnoDB;

CREATE TABLE notification (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  title VARCHAR(140) NOT NULL,
  content VARCHAR(2000) NOT NULL,
  read_at DATETIME(3),
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  INDEX idx_notice_user (user_id,read_at,created_at)
) ENGINE=InnoDB;

INSERT INTO sys_role(code,name,kind,builtin) VALUES
('ADMIN','系统管理员','ADMIN',1),('TEACHER','教师','TEACHER',1),('STUDENT','学生','STUDENT',1);

INSERT INTO sys_permission(code,kind,name,route,sort_no) VALUES
('system.overview','ADMIN','运行总览','/admin',10),
('user.manage','ADMIN','账号管理','/admin/users',20),
('role.manage','ADMIN','角色与菜单','/admin/roles',30),
('course.inspect','ADMIN','课程班级','/admin/courses',40),
('exam.operate','ADMIN','考试运维','/admin/operations',50),
('ai.manage','ADMIN','模型与用量','/admin/ai',60),
('log.read','ADMIN','审计日志','/admin/logs',70),
('config.manage','ADMIN','系统设置','/admin/settings',80),
('course.manage','TEACHER','课程工作台','/teach',10),
('question.manage','TEACHER','题库','/teach/banks',20),
('paper.manage','TEACHER','试卷','/teach/papers',30),
('exam.manage','TEACHER','考试','/teach/exams',40),
('grading.manage','TEACHER','阅卷','/teach/grading',50),
('score.analyze','TEACHER','成绩分析','/teach/results',60),
('ai.teach','TEACHER','智能备课','/teach/ai',70),
('assistant.write','TEACHER','操作助手',NULL,80),
('exam.take','STUDENT','我的考试','/study',10),
('course.join','STUDENT','我的课程','/study/courses',20),
('score.read','STUDENT','考试成绩','/study/results',30),
('wrong.review','STUDENT','错题本','/study/review',40),
('ai.study','STUDENT','学习报告','/study/report',50);
INSERT INTO sys_role_permission(role_id,permission_id)
SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.kind=r.kind;
