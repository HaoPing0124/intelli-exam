-- UTC 日配额。每次调用统一按系统、课程、用户、供应商顺序锁定，网络调用不持锁。
CREATE TABLE ai_quota (
    charge_day DATE NOT NULL,
    scope_key VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    allocated DECIMAL(26,12) NOT NULL DEFAULT 0,
    minute_slot BIGINT NOT NULL DEFAULT 0,
    requests INT NOT NULL DEFAULT 0,
    PRIMARY KEY (charge_day, scope_key),
    CHECK (allocated >= 0)
) ENGINE=InnoDB;

-- 发送前落库。调用中断或缺少有效 usage 时保留预留额，实际费用保持 NULL。
CREATE TABLE ai_call_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    trace_id CHAR(36) NOT NULL,
    actor_id BIGINT NOT NULL,
    course_id BIGINT,
    task VARCHAR(64) NOT NULL,
    template_version VARCHAR(64) NOT NULL,
    data_type VARCHAR(32) NOT NULL,
    capability VARCHAR(16) NOT NULL,
    input_digest CHAR(64) NOT NULL,
    provider VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    model VARCHAR(96) NOT NULL,
    config_digest CHAR(64) NOT NULL,
    price_version VARCHAR(48) NOT NULL,
    reserved DECIMAL(26,12) NOT NULL,
    cost DECIMAL(26,12),
    input_tokens INT,
    output_tokens INT,
    elapsed_ms BIGINT,
    failure VARCHAR(40),
    created_at DATETIME(3) NOT NULL,
    lease_until DATETIME(3) NOT NULL,
    finished_at DATETIME(3),
    FOREIGN KEY (actor_id) REFERENCES sys_user(id),
    FOREIGN KEY (course_id) REFERENCES course(id),
    INDEX idx_ai_time (created_at),
    INDEX idx_ai_trace (trace_id),
    INDEX idx_ai_actor (actor_id, created_at),
    INDEX idx_ai_course (course_id, created_at),
    INDEX idx_ai_active (provider, finished_at, lease_until),
    INDEX idx_ai_pending (cost, created_at)
) ENGINE=InnoDB;
