# 智考云 IntelliExam

高校在线考试与智能题库系统（单机构、中文、桌面优先）。以课程为数据边界，打通身份权限、课程教学、版本化题库、约束与遗传优化组卷、防作弊监考、判分签认、学情分析及 **R10 / R11 / R12 / R14 / R18 / R19 / R20** 全链路 AI 教学能力。

## 界面预览

> 以下截图基于 `feature/exam` 最新前端构建产物（`1680×1050`）配合模拟接口数据实测渲染，实际数值以部署环境为准。

### 登录入口
![智考云登录页](docs/screenshots/login.png)

### 管理端 · 运行总览
![管理端运行总览](docs/screenshots/admin-overview.png)

### 管理端 · 模型与用量（R20 统一 AI 网关）
统一多供应商接入、四维配额与 RPM 限流、熔断状态、预占与实耗费用审计。
![管理端模型与用量](docs/screenshots/admin-ai-usage.png)

### 教师端 · 课程与页内 AI 助手（R14）
基于当前课程上下文的白名单操作助手：支持建课改课、章节调整、同名消歧、预览确认卡片、事务回执与无密钥降级。
![教师端课程与 R14 AI 助手](docs/screenshots/teacher-courses-r14.png)

### 教师端 · 采分点辅助阅卷（R19）
按采分点输出逐字引文定位与分值建议、临界及格优先复核；AI 不直接写成绩，最终分数须由教师独立输入并签认。
![教师端 R19 辅助阅卷](docs/screenshots/teacher-grading-r19.png)

## 核心能力与模块

| 编号 | 模块 | 说明 |
| --- | --- | --- |
| R01 | 身份与系统管理 | 认证会话、刷新锁、角色与自定义菜单授权、审计日志、系统参数与通知中心 |
| R02 | 课程与教学范围 | 课程归属边界（`CourseAccess`）、协作教师、班级名单、邀请码与知识点树 |
| R03 | 版本化题库 | 题目版本与采分点固化、SeaweedFS 私有附件、Excel/Word/PDF 导入审核与分批导出 |
| R04 / R17 | 组卷与优化 | 手工拖拽组卷、Choco Solver 约束求解、遗传优化、A/B 卷同事务冻结与独立验卷 |
| R05 / R06 / R21 | 考试、作答与监考 | 考试策略与名单快照、个人题序编码、并发交卷幂等、断线恢复、接管与实时监考 |
| R07–R09 | 阅卷、统计与复习 | 客观判分、人工签认与勘误、成绩公布与统计分析、错题本与复习计划 |
| R10 / R18 | 课件检索与出题 | 版本化切块检索（`V12`）、撤权阻断与词法兜底；4 类题型 AI 出题、引文核验与审核入库 |
| R11 | 自然语言组卷蓝图 | 库存聚合、蓝图解析、歧义标注与库存预检 |
| R12 | AI 学情诊断报告 | 基于后端指标 ID 渲染师生报告（`V13`），权限与缓存隔离、低样本提示 |
| R14 | 页内操作助手 | 教师白名单课程助手（`V14`），固定锁序、幂等去重、断线回执与确认卡片 |
| R19 | 采分点辅助阅卷 | 脱敏作答逐项证据核验（`V15`）、扣分去重、复核排序与签认对照评估工具 |
| R20 | 统一 AI 网关 | 多供应商适配（`V11`）、四维配额、调用审计、熔断保护与无密钥安全降级 |

完整需求与实测证据见 [唯一需求基线 V2.0](docs/01/IntelliExam-v2.0.md) 与 [进度和证据](docs/progress.md)。

## 技术栈与目录结构

- **后端（Java 21 / Spring Boot / Maven 多模块）**：`exam-common`、`exam-security`、`exam-system`、`exam-course`、`exam-question`、`exam-paper`、`exam-examination`、`exam-grading`、`exam-analysis`、`exam-ai`、`exam-boot`
- **前端（Node 24 / Vue 3.5 / TypeScript 5.9 / Vite 8.4）**：Pinia 4、Vue Router 4.6、Element Plus、ECharts 6、Tiptap 3、SortableJS、DOMPurify
- **数据与基础设施**：MySQL 8.4（Flyway `V1–V15`）、Redis 8.2、RabbitMQ 4.4、SeaweedFS 4.58（S3 私有对象存储）、Nginx

```text
.
├── backend/              # Maven 多模块后端与 Flyway 迁移（V1__ ~ V15__）
├── frontend/             # Vue 3 + Vite 管理端 / 教师端 / 学生端工作台
├── deploy/               # Docker Compose、Nginx、Dockerfile 与 AI 供应商配置示例
├── scripts/              # 开发调试、DeepSeek 冒烟与评分评估脚本
├── tests/                # API 集成测试与模拟模型夹具
└── docs/                 # 需求基线、设计决策、进度证据与页面截图
```

## 快速启动（Docker Compose）

1. **准备环境变量**（切勿提交真实 `.env` 或 API Key）：

```bash
cp .env.example .env
# 编辑 .env，为数据库、Redis、RabbitMQ、JWT_SECRET、S3 等字段填入强随机值
```

2. **一键构建并启动全套服务**：

```bash
docker compose --env-file .env -f deploy/compose.yaml up -d --build
```

启动完成后访问：`http://127.0.0.1:18080`（默认端口可通过 `.env` 中的 `WEB_PORT` 调整）。

仅修改前端代码时，可快速重建前端容器：

```bash
docker compose --env-file .env -f deploy/compose.yaml up -d --build web
```

### 启用 DeepSeek（可选）

不配置模型密钥时系统自动走无密钥安全降级模式，不影响核心考试、建课与人工阅卷流程。如需启用 DeepSeek：

```bash
# 通过受保护的运行时环境变量注入 DEEPSEEK_API_KEY
docker compose --env-file .env -f deploy/compose.yaml -f deploy/compose.deepseek.yaml config --quiet
docker compose --env-file .env -f deploy/compose.yaml -f deploy/compose.deepseek.yaml up -d --build --wait
```

数据权限边界、费用预占与评估脚本用法详见 [页内助手、辅助阅卷与 DeepSeek 配置](docs/06/r14-r19.md)。

## 本地开发与校验

```bash
# 前端（需 Node >= 24.24 < 25）
cd frontend
npm run lint
npm run typecheck
npm test -- --run
npm run build

# 评分评估工具（R19 盲评样本对比）
python3 scripts/evaluate_rubric.py predictions.csv labels.csv
```

## 相关文档

- [页内助手、辅助阅卷与 DeepSeek 配置](docs/06/r14-r19.md)
- [Linux 开发环境与隔离联调](docs/07/local.md)
- [唯一需求基线 V2.0](docs/01/IntelliExam-v2.0.md)
- [开发计划与验收顺序](docs/plan.md)
- [进度、证据和接手入口](docs/progress.md)
- [早期云电脑交接记录](docs/cloud-handoff.md)
