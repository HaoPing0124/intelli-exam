-- R12: AI 学情分析报告缓存表（按身份作用域、用户、课程、场次、统计版本、模型、模板与配置摘要严格隔离）
create table ai_report (
  id                  bigint primary key auto_increment,
  scope               varchar(16) not null,
  actor_id            bigint not null,
  course_id           bigint not null,
  exam_id             bigint not null default 0,
  stats_version       varchar(64) not null,
  model               varchar(128) not null,
  template_version    varchar(32) not null,
  config_digest       varchar(64) not null,
  insufficient_sample tinyint(1) not null default 0,
  metrics_json        json not null,
  payload_json        json not null,
  trace_id            varchar(64) not null,
  created_at          datetime(3) not null default current_timestamp(3),
  unique key uk_ai_report_cache (scope, actor_id, course_id, exam_id, stats_version, model, template_version, config_digest),
  key idx_ai_report_actor (scope, actor_id, course_id, created_at)
) engine=InnoDB;
