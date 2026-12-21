CREATE TABLE sys_config (
    config_key VARCHAR(80) PRIMARY KEY,
    config_value VARCHAR(1024) NOT NULL,
    description VARCHAR(240) NOT NULL,
    updated_by BIGINT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    version INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO sys_config(config_key,config_value,description) VALUES
('institution','智考云','机构显示名称'),
('term','','当前教学学期，留空则建课时不预填'),
('timezone','Asia/Shanghai','新课程默认时区'),
('audit_retention_days','365','审计保留期，清理须另行授权');
