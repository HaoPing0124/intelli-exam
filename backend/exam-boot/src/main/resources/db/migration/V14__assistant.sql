-- 会话只保留最近成功对象与章节排序摘要。操作审计另存 sys_operation_log，清空对话时保留。
CREATE TABLE assistant_session (
  id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
  user_id BIGINT NOT NULL,
  course_id BIGINT,
  chapter_digest CHAR(64),
  awaiting_name BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  UNIQUE KEY uk_assistant_user_session (user_id,id)
) ENGINE=InnoDB;

-- 不留原文。临时提案在终态清除，保留回执、请求和计划摘要供幂等校验。
CREATE TABLE assistant_action (
  id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
  user_id BIGINT NOT NULL,
  session_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_message_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  request_hash CHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL,
  receipt MEDIUMTEXT NOT NULL,
  proposal MEDIUMTEXT,
  plan_hash CHAR(64),
  expires_at DATETIME(3) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  FOREIGN KEY (user_id,session_id) REFERENCES assistant_session(user_id,id) ON DELETE CASCADE,
  UNIQUE KEY uk_assistant_message (user_id,session_id,client_message_id),
  INDEX idx_assistant_session_state (session_id,status)
) ENGINE=InnoDB;
