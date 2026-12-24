# 智考云 · IntelliExam

**面向高校与教学场景的全流程智能在线考试与教学评估平台**（Spring Boot 4.2.1 / Java 21 + Vue 3 / TypeScript + Solar Wind 流光玻璃界面 + 统一 AI 网关与全角色智能助手）。

> 本仓库仅包含干净的源代码、Flyway 初始化迁移脚本与项目文档，**不包含本地 `.env` 密钥及本地测试数据库存档**。

---

## 项目界面预览

### 1. Solar Wind 流光登录页（支持账号登录与免登录体验）
![Solar Wind 登录页](docs/screenshots/01-login-solarwind.png)

### 2. 演示账号与教师工作台（珊瑚焦点卡 · 周历 · KPI 指标卡 · 快捷入口）
![演示账号工作台](docs/screenshots/02-demo-workspace.png)

### 3. 全角色居中 AI 智能助手（真大模型自然语言理解 + 业务接口自动执行）
![AI 智能助手](docs/screenshots/solar/assistant.jpg)

### 4. 管理中心 · AI 网关模型与用量监控
![管理中心模型与用量](docs/screenshots/04-admin-ai-gateway.png)

### 5. 教师端阅卷工作台 & 学生端学习空间
| 教师端主观题阅卷工作台 | 学生端在线考试与学习空间 |
| :---: | :---: |
| ![教师端阅卷](docs/screenshots/solar/grading.jpg) | ![学生端学习空间](docs/screenshots/solar/student.jpg) |

---

## 核心特性

- **教学考评全闭环**：覆盖课程与教学班管理、多级知识点树、多版本题库与批量导入、手工/规则组卷、限时在线考试与实时监考、客观题自动判分与主观题流水阅卷、成绩统计与学生错题本。
- **全角色真 AI 智能助手**：后端 `SmartChatController` 接入统一 `ModelGateway`（支持 DeepSeek / OpenAI 兼容接口），真正调用大模型理解自然语言需求，并可在当前角色权限范围内自动调用真实业务接口完成建课、加章节、建班、建题库、创建/查询账号与快捷跳转；弹窗同时内置「API 设置」支持即时切换自定义模型。
- **企业级 AI 治理与安全降级**：统一网关内置 RPM 限流、全局/课程/用户三级日预算、熔断保护与逐笔 Token 费用审计；未配置 API Key 时自动安全降级，不影响核心考试主流程。
- **Solar Wind 视觉与免登录体验**：流光棱镜玻璃态界面、60fps 流畅侧栏展开与点击自动展开，内置免登录交互式演示工作台（`/demo.html?view=desk`）。

---

## 快速启动（Docker Compose 一键部署）

```bash
# 1. 复制环境变量模板并按需填写密码与可选 DEEPSEEK_API_KEY
cp .env.example .env

# 2. 一键构建并启动数据库、Redis、RabbitMQ、SeaweedFS、后端与前端
docker compose --env-file .env -f deploy/compose.yaml up -d --build
```

启动完成后浏览器访问 **`http://127.0.0.1:18080`**（免登录演示页：`http://127.0.0.1:18080/demo.html?view=desk`）。

---

## 项目完整文档（已内嵌）

全部 6 份标准工程文档均已按项目真实架构与代码编写完成，独立文件存放在 `docs/` 目录，也可直接点击下方折叠面板在线阅读：

- [01-需求规格说明书（PRD）](docs/01-需求规格说明书.md)
- [02-系统设计文档](docs/02-系统设计文档.md)
- [03-数据库设计文档](docs/03-数据库设计文档.md)
- [04-接口设计文档](docs/04-接口设计文档.md)
- [07-部署文档](docs/07-部署文档.md)
- [08-用户使用手册](docs/08-用户使用手册.md)

<details>
<summary><strong>📄 点击展开：01 · 需求规格说明书（PRD）</strong></summary>

# 需求规格说明书（PRD）

> —— 智考云（IntelliExam）项目需求分析与功能定义 ——

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam）智能在线考试与教学评估平台 | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、项目概述

### 1.1 项目背景

面向高校与教育机构的全流程智能在线考试与教学评估平台。传统纸质考试与分散式在线测验存在出题耗时、组卷重复、考中监控困难、主观题阅卷效率低以及考后学情反馈滞后等问题。智考云（IntelliExam）围绕「课程与题库建设 → 智能组卷与考务发布 → 考中防作弊与实时监控 → 客观题自动判分与主观题 AI 辅助阅卷 → 成绩统计与错题学情分析」闭环，为教务管理员、任课教师与学生提供一体化、可审计、安全可控的在线考务服务。

### 1.2 项目目标

1. 建设覆盖「建课—建库—组卷—考试—阅卷—分析」全生命周期的前后端分离在线考务平台，核心主流程完整可用、数据强一致。
2. 深度融合大语言模型（DeepSeek / OpenAI 兼容接口）能力，提供全角色自然语言 AI 智能助手、课件解析出题、自然语言组卷、主观题评分建议与个性化学习报告，同时坚持**统一网关限流、配额审计与人工确认落地**原则。
3. 提供 Solar Wind 流光玻璃视觉体系与免登录演示工作台，兼顾高颜值交互体验与高校真实教学场景的权限隔离与安全合规。

### 1.3 目标用户与角色

- **教务管理员（ADMIN）**：负责全校用户账号生命周期管理、RBAC 角色与菜单权限分配、全校课程与考务运行巡检、AI 供应商网关与预算配额管理、系统参数配置及登录/操作审计日志查询。
- **任课教师（TEACHER）**：负责课程与教学班管理、知识大纲维护、多版本题库建设与批量导入、手工/规则/AI 组卷、考试发布与考中实时监考、客观题复核与主观题阅卷、班级成绩分析与 AI 智能备课。
- **在校学生（STUDENT）**：负责凭班级邀请码加入教学班、参加限时在线考试（支持断线续答与作答暂存）、查看成绩与逐题解析、使用错题本复习并获取 AI 个性化学习报告。

---

## 二、功能需求

### 2.1 功能模块清单

| 编号 | 功能模块 | 优先级 |
| --- | --- | --- |
| F1 | 统一身份认证、RBAC 权限与个人中心 | 必做 |
| F2 | 课程、教学班、知识大纲与题库管理 | 必做 |
| F3 | 多版本试题管理与批量导入/导出 | 必做 |
| F4 | 手工组卷、策略抽题与试卷版本发布 | 必做 |
| F5 | 在线考试发布、限时作答与考中实时监考 | 必做 |
| F6 | 客观题自动判分与主观题流水阅卷 | 必做 |
| F7 | 成绩统计分析、导出与学生错题本 | 必做 |
| F8 | 统一 AI 网关、全角色 AI 助手与智能教学辅助 | 必做 |
| F9 | Solar Wind 演示工作台（免登录体验） | 选做 |

### 2.2 功能需求明细

| 编号 | 功能名称 | 功能详细描述 | 业务规则 | 验收标准 |
| --- | --- | --- | --- | --- |
| F1 | 身份认证与账号管理 | 支持账号密码登录、JWT 双令牌刷新、强制登出、修改密码；管理员可新建/停用/重置教师、学生及管理员账号，支持角色权限配置与操作审计。 | 密码长度不少于 10 位；Token 过期自动续签或踢出；按权限码控制菜单与接口访问。 | 不同角色登录后仅见授权菜单，越权请求返回 `403`，登录与关键写操作均落入审计日志。 |
| F2 | 课程与教学班管理 | 教师创建私有/公开课程、维护多级知识点树、创建教学班并生成班级邀请码、管理选课名单与协作者教师。 | 仅课程所属/协作教师可修改课程；未发布课程不对学生开放；邀请码支持开关与轮换。 | 教师可完成建课、加章节、建班、发布全流程，学生凭邀请码可准确入班。 |
| F3 | 题库与试题版本管理 | 支持单选、多选、判断、填空、简答等题型；支持富文本与图片附件；每次修改生成不可变历史版本；支持模板批量导入预览与确认。 | 试题修改不影响已发布试卷快照；删除仅做逻辑归档；图片通过对象存储签名票据访问。 | 试题增删改查、版本追溯与批量导入全部成功，附件图片正常展示。 |
| F4 | 试卷组卷与发布 | 支持按大题分节手工选题或按题型/难度/知识点规则抽题，校验总分并生成固定版本试卷快照。 | 发布后的试卷不可直接覆盖题目内容，确保考试公平与历史可复现。 | 可成功创建并发布试卷，总分与题量统计准确。 |
| F5 | 在线考试与实时监考 | 教师配置考试时间窗、限时、乱序策略并发布给指定班级；学生进入作答自动生成试卷快照与定时暂存；教师可实时查看作答进度、切屏事件、发布考中通知、强制交卷与单人延时。 | 考中答案逐题幂等保存；支持断线恢复与抢占接管；超时自动收卷。 | 完整走通开考、作答、刷新恢复、交卷与监考指令下发，无丢答现象。 |
| F6 | 阅卷与成绩核定 | 交卷后客观题自动判分；主观题进入流水阅卷队列，支持按题/按卷批阅、调分留痕、答案纠偏重算与成绩正式发布。 | 每次评分变更写入 `grading_history` 与 `exam_score_history` 审计表，不可无痕篡改。 | 客观题自动出分准确，主观题提交后总分实时汇总，成绩发布后学生可见。 |
| F7 | 成绩统计与错题本 | 自动汇总平均分、最高/最低分、分数段分布与知识点掌握度，支持成绩单导出；学生自动沉淀错题并支持按课程/知识点筛选复习。 | 仅已发布成绩的考试纳入统计与学生错题本。 | 教师端图表与花名册数据一致，学生端错题本可查看原题解析并标记掌握状态。 |
| F8 | 统一 AI 网关与智能助手 | 统一通过 `ModelGateway` 接入 DeepSeek / OpenAI 兼容模型，提供全角色居中 AI 对话助手（可理解自然语言并执行建课、加章节、建班、建题库、建账号等操作）、课件出题、主观题评分建议与学习报告。 | 所有外部调用统一计费、限流（RPM / 日预算）与审计留痕；未配置 Key 时安全降级不阻塞考试主流程。 | 配置 Key 后 AI 助手可自然对话并成功调用真实接口执行操作，管理端「模型与用量」准确记录 Token 与调用状态。 |

### 2.3 可选加分功能（已实现）

- Solar Wind 流光玻璃界面主题与 60fps 动效优化、免登录沉浸式演示工作台（`/demo.html?view=desk`）。
- 弹窗内置「API 设置」热切换能力（默认使用后端 `.env` 配置，同时支持临时切换自定义 OpenAI 兼容接口）。
- AI 辅助阅卷优先级队列与可溯源课件切片引用（`question_evidence`）。

---

## 三、非功能需求

| 类别 | 要求项 | 具体要求 |
| --- | --- | --- |
| 性能 | 响应时间 / 并发量 | 常规列表与详情接口 P95 响应时间 < 300ms；作答暂存与交卷通过 Redis 与 RabbitMQ 异步解耦，支持单场百人级并发稳定作答。 |
| 安全 | 登录认证 / 权限控制 / 数据校验 | 全链路 JWT 认证与服务端 RBAC 权限二次校验；密码 BCrypt 哈希存储；入参使用 Jakarta Validation 校验；API Key 仅通过 `.env` 环境变量注入，禁止提交仓库。 |
| 可用性 | 易用性 / 错误提示 / 容错 | 统一错误码与中文可读提示；AI 网关具备熔断器、超时控制与无密钥降级策略，外部模型异常不影响核心考试与阅卷功能。 |
| 兼容性 | 浏览器 / 分辨率 | 兼容 Chrome、Edge、Firefox、Safari 最新稳定版；适配 1280px–2560px 桌面端及平板/移动端响应式布局。 |
| 可维护性 | 代码规范 / 注释 / 文档 | 后端采用 Maven 11 模块按领域分层解耦；前端采用 TypeScript 严格类型校验（`vue-tsc --noEmit` 零错误）；数据库使用 Flyway 版本化迁移脚本（`V1`–`V15`）。 |

---

## 四、核心业务流程

### 4.1 教学与在线考试全闭环流程

```mermaid
flowchart LR
    A[教师建课与维护知识点] --> B[建设题库 / AI 课件出题]
    B --> C[手工或策略组卷并发布]
    C --> D[创建考试并关联教学班]
    D --> E[学生限时在线作答与暂存]
    E --> F[考中监控 / 强制交卷 / 延时]
    F --> G[客观题自动判分 + 主观题 AI 辅助阅卷]
    G --> H[发布成绩与学情统计]
    H --> I[学生错题本复习与 AI 学习报告]
```

### 4.2 全角色 AI 智能助手执行流程

```mermaid
flowchart LR
    U[用户输入自然语言需求] --> G[SmartChatController / ModelGateway]
    G --> L[DeepSeek 大模型理解意图与角色权限]
    L --> D{是否需执行系统操作?}
    D -- 否 --> R1[直接返回专业中文回答]
    D -- 是 --> A[返回回答 + 结构化 action 指令]
    A --> E[前端携当前用户 JWT 调用受权 REST 接口]
    E --> R2[展示回复 + 绿色执行回执与直达按钮]
```

---

## 五、验收标准

- **功能验收**：F1–F8 所有必做功能均可正常运行，无阻塞性 Bug，管理员、教师、学生三端主流程完整闭环。
- **权限与安全验收**：三类角色菜单与接口严格隔离，密码策略、审计日志、AI 网关限流及 `.env` 密钥隔离均通过验证。
- **AI 能力验收**：配置有效 API Key 后，全角色居中 AI 助手可自然对话并真实执行创建课程、添加章节、创建账号等基础业务操作；无 Key 状态下系统安全降级且考试主流程不受影响。
- **部署与文档验收**：提供 Docker Compose 一键部署方案，随源码一并提交 PRD、系统设计、数据库设计、接口设计、部署文档与用户使用手册。

</details>

<details>
<summary><strong>🏗️ 点击展开：02 · 系统设计文档</strong></summary>

# 系统设计文档

> 交付物 2 · 智考云（IntelliExam）概要与详细设计

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam） | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、系统概述

智考云（IntelliExam）是一套采用前后端分离、领域模块化架构设计的智能在线考试与教学评估系统。系统将教务管理、课程教学、多版本题库、组卷发布、在线考试、实时监考、流水阅卷、学情分析与统一 AI 网关拆分为清晰的业务边界，既支持单机 Docker Compose 快速部署，也具备面向高并发考试场景的异步解耦与横向扩展能力。

---

## 二、总体架构设计

```mermaid
flowchart TB
    subgraph Client[表现层 · 前端 SPA]
        WEB[Vue 3 + TypeScript + Element Plus<br/>Solar Wind 界面 / 统一居中 AI 助手]
    end
    subgraph Proxy[接入与静态托管层]
        NGX[Nginx 反向代理 :18080<br/>静态资源分发 + /api/v1 转发]
    end
    subgraph App[应用层 · Spring Boot 4.2.1 / Java 21]
        SEC[exam-security 认证与 RBAC]
        SYS[exam-system 账号/角色/审计]
        CRS[exam-course 课程/班级/知识点]
        QST[exam-question 多版本题库/导入]
        PPR[exam-paper 组卷与快照]
        EXM[exam-examination 作答/监考]
        GRD[exam-grading 自动判分/阅卷]
        ANA[exam-analysis 统计/错题本]
        AI[exam-ai 统一网关/智能助手/出题/报告]
    end
    subgraph Data[数据与基础设施层]
        MYSQL[(MySQL 8.4.11<br/>主业务库 + Flyway V1~V15)]
        REDIS[(Redis 8.2.2<br/>会话/限流/热缓存)]
        MQ[(RabbitMQ 4.4.2<br/>交卷/统计/索引异步队列)]
        S3[(SeaweedFS 4.58<br/>S3 兼容图片与课件存储)]
        LLM((DeepSeek / OpenAI 兼容 API))
    end

    WEB --> NGX --> App
    App --> MYSQL
    App --> REDIS
    App --> MQ
    App --> S3
    AI --> LLM
```

| 分层 | 职责说明 | 主要技术/组件 |
| --- | --- | --- |
| 表现层（前端） | 提供管理员/教师/学生三端工作台、Solar Wind 动效与免登录演示页、统一居中 AI 助手弹窗、考中作答与可视化报表。 | Vue 3.5 / Vite 8 / TypeScript 5.9 / Element Plus / Pinia / ECharts / TipTap |
| 应用层（后端） | 负责 JWT 鉴权、RBAC 权限校验、领域业务编排、事务一致性、Outbox 事件发布与统一 AI 网关治理。 | Spring Boot 4.2.1 / Java 21 / Spring Security / Spring JDBC / Spring AI OpenAI |
| 数据层 | 负责关系型业务数据持久化、缓存与限流计数、异步消息可靠投递、题目图片与课件对象存储。 | MySQL 8.4.11 / Redis 8.2.2 / RabbitMQ 4.4.2 / SeaweedFS 4.58 |
| 部署层 | 提供多阶段构建镜像、健康检查、命名数据卷持久化、Nginx 反向代理及 `.env` 环境变量隔离。 | Docker / Docker Compose / Nginx |

---

## 三、技术选型

| 技术栈 | 版本 | 用途 | 选型理由 |
| --- | --- | --- | --- |
| Spring Boot + Java | 4.2.1 / Java 21 | 后端应用框架与运行环境 | 长期支持版本，原生支持虚拟线程、Record 与现代并发特性，生态成熟。 |
| Flyway + Spring JDBC | 随 Boot 4.2.1 | 数据库版本迁移与轻量 SQL 访问 | 15 个版本化 SQL 脚本保障表结构可追溯；轻量 JDBC 避免复杂 ORM 黑盒开销，便于精准索引优化。 |
| MySQL | 8.4.11 | 核心业务关系型数据库 | 成熟稳定的事务引擎（InnoDB），支持 JSON 字段与复杂统计查询。 |
| Redis | 8.2.2-alpine | 令牌黑名单、接口限流、热点缓存 | 高吞吐低延迟，支撑考中并发与 AI 网关 RPM 频控。 |
| RabbitMQ | 4.4.2 | 异步事件总线 | 配合数据库 Outbox 模式解耦交卷判分、成绩重算与课件切片索引。 |
| SeaweedFS | 4.58 | S3 兼容对象存储 | 轻量单容器部署，存储题目附图与教学课件，支持签名票据安全访问。 |
| Vue 3 + Vite + TS | 3.5.47 / 8.4.4 / 5.9.3 | 前端 SPA 框架与构建链 | 组合式 API 逻辑复用度高，TypeScript 静态检查大幅降低接口联调缺陷。 |
| Element Plus + Pinia + ECharts | 2.14.9 / 4.1.1 / 6.1.0 | UI 组件、状态管理与图表渲染 | 组件体系完备，结合自定义 Solar Wind CSS 变量实现统一玻璃态视觉。 |

---

## 四、模块划分

| 模块名称 | 职责 | 关键类/文件 | 备注 |
| --- | --- | --- | --- |
| `exam-common` | 统一响应体、异常模型、数据库封装、加密与链路追踪 | `Api.java`、`Problem.java`、`Db.java`、`TraceFilter.java` | 所有业务模块基础依赖 |
| `exam-security` | JWT 签发与验签、登录会话上下文、RBAC 权限拦截 | `Actor.java`、`Sessions.java` | 保证零越权访问 |
| `exam-system` | 账号、角色、权限、系统参数、通知与审计日志 | `AuthController.java`、`AccountController.java`、`SystemController.java` | 管理中心核心后端 |
| `exam-course` | 课程、教学班、邀请码入班、知识点树与题库容器 | `CourseController.java`、`CourseService.java` | 教学组织基础域 |
| `exam-question` | 多版本试题维护、附件票据、批量导入预览与导出 | `QuestionController.java`、`ImportController.java`、`FileController.java` | 支持版本不可变追溯 |
| `exam-paper` | 手工/策略组卷、试卷分节与版本发布 | `PaperController.java` | 发布生成试卷快照 |
| `exam-examination` | 考试调度、限时作答、断线续答、考中实时监考与延时 | `ExamController.java`、`AttemptController.java`、`MonitorController.java` | 高并发核心域 |
| `exam-grading` | 客观题自动判分、主观题流水阅卷、调分审计与重算 | `GradeController.java` | 变更全留痕 |
| `exam-analysis` | 考试成绩统计、成绩导出、学生错题本与变式练习 | `StatisticsController.java`、`WrongController.java` | 教学评估闭环 |
| `exam-ai` | 统一模型网关、配额账本、全角色 AI 对话、出题、阅卷建议与学习报告 | `ModelGateway.java`、`SpringModelGateway.java`、`SmartChatController.java`、`AssistantService.java` | 支持 DeepSeek / OpenAI 兼容 |
| `exam-boot` | 启动装配、Flyway SQL 迁移脚本与全局配置 | `V1__system_config.sql` ~ `V15__rubric_advice.sql` | 统一打包入口 |

---

## 五、核心功能设计

### 5.1 用户登录与双令牌鉴权流程

```mermaid
sequenceDiagram
    participant U as 浏览器前端
    participant A as AuthController
    participant D as MySQL(sys_user / auth_session)
    U->>A: POST /api/v1/auth/login (account, password)
    A->>D: 校验账号状态与 BCrypt 密码哈希
    D-->>A: 返回用户角色与授权集合
    A->>D: 写入 auth_session 会话记录与 sys_login_log
    A-->>U: 返回 accessToken + refreshToken + profile(含菜单)
    U->>A: 后续请求携带 Authorization: Bearer <accessToken>
```

### 5.2 全角色 AI 助手自然语言理解与业务执行流程

1. 用户在居中 `UnifiedAiModal` 输入任意自然语言需求（如「创建一个新课程 C语言」或教学咨询）。
2. 前端收集当前角色与实时课程上下文，调用 `POST /api/v1/ai/chat`（或弹窗「API 设置」中配置的自定义接口）。
3. 后端 `SmartChatController` 组装角色感知系统提示词与系统能力清单，通过 `ModelGateway.chat()` 调用外部大模型（默认 DeepSeek `deepseek-chat`），并由 `GatewayLedger` 记录 Token、延迟与费用账本。
4. 大模型理解意图后返回自然语言回复；若需要执行系统功能，在回复末尾附带结构化 ```` ```action {...} ``` ```` 指令。
5. 前端解析 `action` 指令，携当前用户真实 JWT 调用受 RBAC 保护的业务接口（如 `POST /api/v1/courses`、`POST /api/v1/users`），展示绿色执行回执与直达链接。

---

## 六、关键设计决策

| 设计问题 | 可选方案 | 最终选择 | 理由 |
| --- | --- | --- | --- |
| AI 是否直接操作数据库 | A. 模型直连 SQL/Service 写库；B. 网关输出提案/动作，由受权业务接口校验后执行 | 方案 B（受权业务接口执行） | 防止提示词注入与越权写入，确保所有写入复用同一套权限与审计校验。 |
| 考中交卷与统计解耦 | A. 交卷同步计算全部统计；B. 数据库 Outbox + RabbitMQ 异步事件 | 方案 B（Outbox + MQ） | 避免集中交卷瞬间拖垮数据库，保证事务提交与消息投递最终一致。 |
| 试题修改对历史考试的影响 | A. 原地覆盖题目；B. 试题版本表（`question_version`）+ 试卷快照 | 方案 B（不可变版本快照） | 保证历史考试成绩与复核记录永远可追溯，不因题库订正失真。 |
| 外部 AI 密钥管理 | A. 硬编码或明文入库；B. `.env` 环境变量注入 + `compose.yaml` 自动挂载 | 方案 B（环境变量注入） | 彻底隔离密钥与 Git 仓库，未配置 Key 时网关自动降级，不影响核心考务。 |

---

## 七、设计评审记录

| 评审问题 | 处理结果 |
| --- | --- |
| 管理员端与学生端原缺少 AI 对话入口，且页面滚动时 `.topbar.scrolled::before` 因 `position: static` 遮挡全屏 | 已新增全角色 `SmartChatController` 与居中 `UnifiedAiModal`，并将 `.workspace .topbar` 修正为 `position: relative` 并禁用旧遮罩伪元素。 |
| 默认 `compose.yaml` 未自动挂载 DeepSeek 配置导致重启容器后提示「模型未配置」 | 已将 `ai-provider.example.yml` 挂载与 `AI_API_KEY`/`DEEPSEEK_API_KEY` 兼容直接集成至 `deploy/compose.yaml`，默认模型调整为 `deepseek-chat`。 |

</details>

<details>
<summary><strong>🗄️ 点击展开：03 · 数据库设计文档（DB Schema）</strong></summary>

# 数据库设计文档

> 交付物 3 · 智考云（IntelliExam）数据库结构设计（DB Schema）

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam） | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、数据库概述

| 数据库名 | 字符集 | 存储引擎 | 备注 |
| --- | --- | --- | --- |
| `intelliexam`（由 `.env` 中 `DB_NAME` 指定） | `utf8mb4`（`utf8mb4_0900_ai_ci`） | InnoDB | 使用 MySQL 8.4.11，通过 Flyway 15 个脚本（`V1`–`V15`）自动初始化与演进 |

---

## 二、ER 图

```mermaid
erDiagram
    sys_user ||--o{ sys_user_role : has
    sys_role ||--o{ sys_user_role : assigned
    sys_role ||--o{ sys_role_permission : grants
    sys_permission ||--o{ sys_role_permission : granted
    sys_user ||--o{ course : creates
    course ||--o{ teaching_class : contains
    teaching_class ||--o{ class_member : enrolls
    sys_user ||--o{ class_member : joins
    course ||--o{ knowledge_point : outlines
    course ||--o{ question_bank : owns
    question_bank ||--o{ question : stores
    question ||--o{ question_version : versions
    course ||--o{ paper : has
    paper ||--o{ paper_version : snapshots
    course ||--o{ exam : schedules
    exam ||--o{ exam_attempt : tracks
    exam_attempt ||--o{ exam_answer : records
    exam_answer ||--o{ grading_record : grades
    exam ||--o{ exam_score : summarizes
    sys_user ||--o{ ai_call_log : invokes
```

---

## 三、表清单汇总（共 15 个 Flyway 迁移模块）

| 迁移脚本 | 核心数据表 | 说明 | 对应模块 |
| --- | --- | --- | --- |
| `V1__system_config.sql` | `sys_config` | 全局系统参数（默认学期、时区、机构名等） | `exam-system` |
| `V2__identity.sql` | `sys_user`, `sys_role`, `sys_permission`, `sys_user_role`, `sys_role_permission`, `auth_session`, `sys_login_log`, `sys_operation_log`, `notification` | 账号、RBAC 角色权限、登录会话、审计日志与站内通知 | `exam-security` / `exam-system` |
| `V3__teaching.sql` | `course`, `course_teacher`, `teaching_class`, `course_class`, `class_member`, `knowledge_point`, `question_bank` | 课程、协作教师、教学班、选课名单、知识点树与题库 | `exam-course` |
| `V4__question_versions.sql` | `file_resource`, `question`, `question_version`, `question_option`, `question_knowledge`, `question_attachment`, `import_batch` | 多版本试题、选项、知识点映射、附件与批量导入批次 | `exam-question` |
| `V5__papers.sql` | `paper`, `paper_version`, `paper_section`, `paper_question`, `paper_rule` | 试卷主表、发布快照版本、大题分节、试题关联与抽题规则 | `exam-paper` |
| `V6__exam_policy.sql` | `exam`, `exam_class`, `exam_candidate`, `exam_candidate_class` | 考试安排、参考班级与考生准考资格 | `exam-examination` |
| `V7__attempt_delivery.sql` | `exam_attempt`, `attempt_question`, `exam_answer`, `exam_event`, `submission_receipt`, `outbox_event`, `processed_event` | 考中作答会话、答卷题目顺序、逐题答案、监考事件、交卷回执与 Outbox 幂等表 | `exam-examination` |
| `V8__grading.sql` | `exam_key_correction`, `grading_record`, `grading_history`, `exam_score`, `exam_score_history` | 答案纠偏、阅卷评分记录、调分审计历史与总分快照 | `exam-grading` |
| `V9__analysis.sql` | `exam_statistics`, `wrong_question`, `wrong_source`, `practice_record` | 考试统计分析、学生错题本、错题来源与变式练习记录 | `exam-analysis` |
| `V10__proctor.sql` | `exam_notice`, `exam_extension`, `attempt_extension` | 考中广播通知、全场延时与单人延时记录 | `exam-examination` |
| `V11__ai_gateway.sql` | `ai_quota`, `ai_call_log` | AI 网关日预算配额与每次调用的 Token/耗时/费用审计账本 | `exam-ai` |
| `V12__ai_materials_and_generation.sql` | `material`, `material_version`, `material_chunk`, `index_job`, `ai_generation_draft`, `question_evidence` | 教学课件、切片索引、AI 生成试题草稿与溯源证据 | `exam-ai` |
| `V13__ai_reports.sql` | `ai_report` | 教师/学生 AI 学情分析报告存档 | `exam-ai` |
| `V14__assistant.sql` | `assistant_session`, `assistant_action` | 教师端操作助手会话与提案回执记录 | `exam-ai` |
| `V15__rubric_advice.sql` | `rubric_advice`, `rubric_advice_access` | 主观题 AI 评分建议与数据访问审计 | `exam-ai` |

---

## 四、数据字典（核心表结构）

### 4.1 用户表（`sys_user`）

| 字段名 | 类型/长度 | 允许空 | 默认值 | 主键/外键 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `id` | BIGINT | 否 | 自增 | 主键 | 用户主键 ID |
| `account` | VARCHAR(64) | 否 | 无 | 唯一键 | 登录账号（工号/学号/用户名） |
| `display_name` | VARCHAR(64) | 否 | 无 | — | 用户显示姓名 |
| `student_no` | VARCHAR(64) | 是 | NULL | — | 学生学号（非学生可为空） |
| `password_hash` | VARCHAR(120) | 否 | 无 | — | BCrypt 加密密码哈希 |
| `status` | VARCHAR(16) | 否 | `'ACTIVE'` | — | 账号状态（`ACTIVE` / `DISABLED`） |
| `created_at` | DATETIME(3) | 否 | CURRENT_TIMESTAMP(3) | — | 创建时间（UTC） |

### 4.2 课程表（`course`）

| 字段名 | 类型/长度 | 允许空 | 默认值 | 主键/外键 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `id` | BIGINT | 否 | 自增 | 主键 | 课程主键 ID |
| `name` | VARCHAR(120) | 否 | 无 | — | 课程名称 |
| `norm_name` | VARCHAR(120) | 否 | 无 | 普通索引 | 归一化课程名（用于查重与检索） |
| `term` | VARCHAR(32) | 否 | 无 | — | 开课学期（如 `2026-2027-1`） |
| `visibility` | VARCHAR(16) | 否 | `'PRIVATE'` | — | 可见状态（`PRIVATE` / `PUBLISHED` / `ARCHIVED`） |
| `created_by` | BIGINT | 否 | 无 | 外键(`sys_user.id`) | 创建教师 ID |
| `version` | INT | 否 | `1` | — | 乐观锁版本号 |

### 4.3 考试与作答核心表（`exam` / `exam_attempt`）

| 字段名 | 类型/长度 | 允许空 | 默认值 | 主键/外键 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `id` | BIGINT | 否 | 自增 | 主键 | 考试/作答主键 ID |
| `course_id` | BIGINT | 否 | 无 | 外键(`course.id`) | 所属课程 ID |
| `paper_version_id` | BIGINT | 否 | 无 | 外键(`paper_version.id`) | 绑定的不可变试卷快照版本 ID |
| `status` | VARCHAR(24) | 否 | `'DRAFT'` | — | 考试/作答状态机（草稿/已发布/进行中/已交卷/已结束） |
| `start_at` / `end_at` | DATETIME(3) | 否 | 无 | — | 考试开放起止时间（UTC） |

### 4.4 AI 调用审计表（`ai_call_log`）

| 字段名 | 类型/长度 | 允许空 | 默认值 | 主键/外键 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `id` | BIGINT | 否 | 自增 | 主键 | 日志主键 ID |
| `actor_id` | BIGINT | 否 | 无 | — | 发起调用的用户 ID |
| `provider_id` | VARCHAR(64) | 否 | 无 | — | AI 供应商标识（如 `deepseek-official`） |
| `model` | VARCHAR(64) | 否 | 无 | — | 实际调用模型名（如 `deepseek-chat`） |
| `task` | VARCHAR(40) | 否 | 无 | — | 业务场景（`SMART_CHAT` / `ASSISTANT` / `GENERATION` / `REPORT` / `RUBRIC`） |
| `prompt_tokens` / `completion_tokens` | INT | 否 | `0` | — | 输入/输出 Token 消耗 |
| `estimated_cost` | DECIMAL(12,6) | 否 | `0` | — | 按单价版本估算的费用 |
| `status` | VARCHAR(24) | 否 | 无 | — | 调用结果状态（成功/限流/熔断/失败） |

---

## 五、索引与约束设计

| 表名 | 索引/约束名 | 字段 | 类型 | 说明 |
| --- | --- | --- | --- | --- |
| `sys_user` | `uk_sys_user_account` | `account` | UNIQUE | 保证登录账号全局唯一 |
| `course` | `idx_course_norm_term` | `norm_name, term` | INDEX | 加速同名课程检索与查重 |
| `teaching_class` | `uk_class_invite_code` | `invite_code` | UNIQUE | 保证学生加班邀请码唯一 |
| `exam_attempt` | `uk_attempt_exam_student` | `exam_id, student_id` | UNIQUE | 防止同一考生重复开考 |
| `processed_event` | `pk_processed_event` | `event_id` | PRIMARY | 保障 MQ 消费者消息处理严格幂等 |
| `ai_call_log` | `idx_ai_log_created_actor` | `created_at, actor_id` | INDEX | 加速管理端按时间范围统计用量与审计查询 |

---

## 六、初始化数据说明

- **Flyway 自动初始化**：应用首次启动时自动执行 `V1`–`V15` 迁移脚本，预置系统默认参数（`sys_config`）、三大内置角色（`ADMIN`、`TEACHER`、`STUDENT`）及全部细粒度权限码与菜单映射（`sys_permission`、`sys_role_permission`）。
- **初始管理员引导**：首次启动时后端根据 `.env` 中的 `BOOTSTRAP_PASSWORD` 自动创建默认管理员账号 `admin`；若未设置，则生成随机初始密码并输出至后端启动日志。
- **测试数据隔离**：本地运行测试产生的业务账号、课程、题库与考试记录均保存在 Docker 命名卷（`mysql-data`、`redis-data`、`broker-data`、`storage-data`）中，**不包含在 Git 源码仓库内**。

</details>

<details>
<summary><strong>🔌 点击展开：04 · 接口设计文档（REST API）</strong></summary>

# 接口设计文档

> 交付物 4 · 智考云（IntelliExam）REST API 设计规范

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam） | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、接口规范约定

- **风格**：RESTful；统一 URL 前缀 `/api/v1`；请求与响应数据格式均为 `application/json; charset=UTF-8`（文件上传除外）。
- **认证**：JWT Bearer Token，请求头携带 `Authorization: Bearer <accessToken>`；登录与健康检查接口免鉴权。
- **统一返回结构**：

```json
{
  "code": "OK",
  "message": "ok",
  "data": {},
  "traceId": "c8f1a2b3d4e5"
}
```

---

## 二、错误码约定

| HTTP 状态码 / 业务码 | 含义 | 说明 |
| --- | --- | --- |
| `200` / `OK` | 成功 | 请求处理成功，`data` 返回业务负载 |
| `400` / `BAD_REQUEST` | 参数或业务校验失败 | 字段缺失、密码不足 10 位、状态机不允许等 |
| `401` / `UNAUTHENTICATED` | 未登录或令牌失效 | 需重新登录或使用 `refreshToken` 刷新 |
| `403` / `FORBIDDEN` | 无权限 | 当前角色缺少接口所需权限码或非资源归属人 |
| `404` / `NOT_FOUND` | 资源不存在 | 指定的课程、试卷、考试或记录不存在 |
| `409` / `CONFLICT` | 数据冲突 | 账号已存在、并发版本乐观锁冲突等 |
| `429` / `TOO_MANY_REQUESTS` | 触发频控限流 | 超过接口或 AI 网关 RPM/日预算限制 |
| `500` / `INTERNAL_ERROR` | 服务器内部错误 | 附带 `traceId` 供日志定位 |

---

## 三、核心接口清单汇总

| 接口名称 | 方法 | URL | 说明 | 权限要求 |
| --- | --- | --- | --- | --- |
| 健康检查 | `GET` | `/api/v1/health` | 探活与容器健康检查 | 公开 |
| 账号密码登录 | `POST` | `/api/v1/auth/login` | 获取双令牌与角色菜单 | 公开 |
| 获取当前用户信息 | `GET` | `/api/v1/auth/me` | 查询当前登录态与权限列表 | 已登录 |
| 查询/创建账号 | `GET` / `POST` | `/api/v1/users` | 分页查询或新增用户账号 | `user.manage` |
| 查询/创建课程 | `GET` / `POST` | `/api/v1/courses` | 获取课程列表或新建课程 | `course.manage` / `course.inspect` / `course.join` |
| 添加知识点/章节 | `POST` | `/api/v1/knowledge-points` | 为课程新增章节/知识节点 | `course.manage` |
| 创建教学班 / 邀请码加班 | `POST` | `/api/v1/classes` / `/api/v1/classes/join` | 教师建班或学生入班 | `course.manage` / `course.join` |
| 创建题库 / 维护试题 | `POST` | `/api/v1/question-banks` / `/api/v1/questions` | 新建题库与多版本试题 | `question.manage` |
| 创建与发布试卷 | `POST` | `/api/v1/papers` / `/api/v1/papers/{id}/publish` | 组卷并固化试卷快照 | `paper.manage` |
| 创建与发布考试 | `POST` | `/api/v1/exams` / `/api/v1/exams/{id}/publish` | 安排考试并开放给班级 | `exam.manage` |
| 开考/暂存/交卷 | `POST` / `PUT` | `/api/v1/exams/{id}/attempts` / `/api/v1/attempts/{id}/submit` | 学生在线作答全流程 | `exam.take` |
| 阅卷与发布成绩 | `GET` / `POST` | `/api/v1/grading` | 主观题评分与成绩核定 | `grading.manage` |
| 成绩统计与错题本 | `GET` | `/api/v1/statistics` / `/api/v1/wrong-questions` | 学情汇总与错题复盘 | `score.analyze` / `wrong.review` |
| 全角色 AI 对话状态 | `GET` | `/api/v1/ai/chat/status` | 检测后端大模型可用状态 | 已登录（全角色） |
| 全角色 AI 智能对话 | `POST` | `/api/v1/ai/chat` | 调用统一网关理解意图并返回回复/指令 | 已登录（全角色） |
| AI 网关监控与审计 | `GET` | `/api/v1/ai/admin/overview` / `/api/v1/ai/admin/calls` | 预算消耗、成功率与调用日志 | `ai.manage` |

---

## 四、核心接口详情

### 4.1 账号密码登录

| 请求方式 | 请求路径 |
| --- | --- |
| `POST` | `/api/v1/auth/login` |

**请求参数**：

| 参数名 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `account` | String | 是 | 登录账号 |
| `password` | String | 是 | 登录密码 |

**请求示例**：

```json
{
  "account": "admin",
  "password": "YourBootstrapPassword"
}
```

**响应示例**：

```json
{
  "code": "OK",
  "message": "ok",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "profile": {
      "id": "1",
      "account": "admin",
      "displayName": "系统管理员",
      "kind": "ADMIN"
    }
  }
}
```

### 4.2 全角色 AI 智能对话

| 请求方式 | 请求路径 |
| --- | --- |
| `POST` | `/api/v1/ai/chat` |

**请求参数**：

| 参数名 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `message` | String | 是 | 用户自然语言消息（最多 2000 字） |
| `history` | Array | 否 | 最近对话轮次 `[{"role":"user|assistant","content":"..."}]` |
| `context` | String | 否 | 当前页面或课程摘要上下文 |

**请求示例**：

```json
{
  "message": "帮我创建一个新课程 C语言程序设计",
  "history": [],
  "context": "当前教师共有 0 门课程。"
}
```

**响应示例**：

```json
{
  "code": "OK",
  "message": "ok",
  "data": {
    "reply": "好的，马上为你创建《C语言程序设计》课程。
```action
{"action":"course.create","name":"C语言程序设计"}
```",
    "model": "deepseek-chat",
    "traceId": "9a1f2c3e4b5d"
  }
}
```

### 4.3 创建课程

| 请求方式 | 请求路径 |
| --- | --- |
| `POST` | `/api/v1/courses` |

**请求参数**：

| 参数名 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | String | 是 | 课程名称 |
| `term` | String | 是 | 学期标识（如 `2026-2027-1`） |
| `timezone` | String | 否 | 时区，默认 `Asia/Shanghai` |
| `description` | String | 否 | 课程简介 |

</details>

<details>
<summary><strong>🚀 点击展开：07 · 部署文档</strong></summary>

# 部署文档

> 交付物 7 · 智考云（IntelliExam）部署手册

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam） | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、部署环境要求

| 软件 | 版本 | 用途 |
| --- | --- | --- |
| Docker / Docker Compose | Docker 24+ / Compose v2 | 推荐一键容器化部署（内置 JDK 21、Node 24、Nginx 与中间件） |
| JDK（非容器源码部署时） | 21+ | 后端 Spring Boot 4.2.1 编译与运行 |
| Node.js（非容器源码部署时） | 24.x | 前端 Vite 8 构建 |
| MySQL | 8.4.11 | 核心业务数据库（容器已内置） |
| Redis / RabbitMQ / SeaweedFS | 8.2.2 / 4.4.2 / 4.58 | 缓存限流、异步队列与 S3 附件存储（容器已内置） |
| Nginx | 1.27+（镜像内置） | 前端静态托管与 `/api/v1` 反向代理 |

---

## 二、部署步骤

### （1）准备环境变量配置

复制示例模板生成本地 `.env`（该文件已被 `.gitignore` 忽略，**严禁提交到 GitHub**）：

```bash
cp .env.example .env
```

按需填写数据库密码、JWT 密钥、初始管理员密码 `BOOTSTRAP_PASSWORD` 以及可选的 AI 密钥 `DEEPSEEK_API_KEY`。

### （2）数据库初始化

无需手工导入 SQL。启动后端容器 `app` 时，**Flyway** 会自动连接 `db` 容器并按序执行 `backend/exam-boot/src/main/resources/db/migration/V1__*.sql` 至 `V15__*.sql` 完成全部表结构与默认角色权限初始化。

### （3）一键构建并启动前后端与全部中间件

```bash
docker compose --env-file .env -f deploy/compose.yaml up -d --build
```

该命令会自动完成：
1. 启动 `db`（MySQL 8.4）、`redis`、`broker`（RabbitMQ）、`storage`（SeaweedFS）并等待健康检查通过；
2. 构建并启动后端 `app` 服务（自动挂载 `deploy/ai-provider.example.yml` 并读取 `.env` 中的 `DEEPSEEK_API_KEY` 或 `AI_API_KEY`）；
3. 构建前端静态产物并启动 `web`（Nginx），映射至 `http://127.0.0.1:18080`。

---

## 三、配置说明

| 配置文件 | 配置项 | 说明 |
| --- | --- | --- |
| `.env`（参考 `.env.example`） | `DB_*` / `REDIS_PASSWORD` / `MQ_*` / `S3_*` / `JWT_SECRET` | 各基础设施连接凭据与签名密钥，生产环境必须使用高强度随机值 |
| `.env` | `BOOTSTRAP_PASSWORD` | 首次启动自动创建的默认 `admin` 账号初始密码（建议 12 位以上含大小写字母与数字） |
| `.env` | `DEEPSEEK_API_KEY`（或 `AI_API_KEY`） / `AI_MODEL` | 配置后自动启用 DeepSeek / OpenAI 兼容大模型（默认 `deepseek-chat`）；留空则自动降级离线模式 |
| `deploy/compose.yaml` | `WEB_PORT`（默认 `18080`） | 前端 Nginx 宿主机访问端口 |
| `deploy/ai-provider.example.yml` | `daily-budget` / `rpm` / `allowed` | AI 网关全局/课程/用户级日预算、每分钟请求上限与允许外发的数据类别 |

---

## 四、启动与验证

1. **检查容器状态**：
   ```bash
   docker compose --env-file .env -f deploy/compose.yaml ps
   ```
   确认 `db`、`redis`、`broker`、`storage`、`app`、`web` 均为 `Up (healthy)`。
2. **验证后端健康接口**：
   访问 `http://127.0.0.1:18080/api/v1/health`，返回 `{"code":"OK",...}` 即服务正常。
3. **验证前端与 AI 能力**：
   - 浏览器打开 `http://127.0.0.1:18080`，应看到 Solar Wind 流光登录页；
   - 点击「免登录体验」可直接进入交互式演示工作台；
   - 使用 `admin` 与 `.env` 中的 `BOOTSTRAP_PASSWORD` 登录后，可在「模型与用量」查看 AI 网关健康状态，点击左侧 AI 球打开居中智能助手验证对话。

---

## 五、常见问题

| 问题 | 原因 | 解决方法 |
| --- | --- | --- |
| 登录后 AI 助手提示模型未配置或调用失败 | `.env` 未填写 `DEEPSEEK_API_KEY` / `AI_API_KEY`，或修改 `.env` 后未重建 `app` 容器 | 填写有效 Key 后执行 `docker compose --env-file .env -f deploy/compose.yaml up -d app`，或点击弹窗右上角「API 设置」临时测试。 |
| 忘记 `admin` 初始密码 | 未在 `.env` 指定 `BOOTSTRAP_PASSWORD` | 执行 `docker compose -f deploy/compose.yaml logs app | grep -i bootstrap` 查看首次生成的随机密码。 |
| 需要彻底清空本地测试数据重新初始化 | 本地测试数据保存在 Docker 命名卷中 | 执行 `docker compose -f deploy/compose.yaml down -v` 删除数据卷后重新 `up -d` 即可回到干净初始库。 |

</details>

<details>
<summary><strong>📖 点击展开：08 · 用户使用手册</strong></summary>

# 用户使用手册

> 交付物 8 · 智考云（IntelliExam）操作指南

| 项目名称 | 文档版本 | 编写人 | 编写日期 | 评审状态 |
| --- | --- | --- | --- | --- |
| 智考云（IntelliExam） | V1.0 | IntelliExam 项目组 | 2026-12-24 | 已评审 |

---

## 一、系统简介

智考云（IntelliExam）是面向教务管理员、任课教师与在校学生的智能在线考试与教学评估平台。平台整合了课程教学、题库组卷、考中监考、AI 辅助阅卷、成绩分析、错题复习与全角色自然语言 AI 智能助手，并提供免登录演示工作台供快速体验。

---

## 二、使用环境

- **推荐浏览器**：Chrome 120+、Microsoft Edge 120+、Firefox 120+ 或 Safari 17+。
- **默认访问地址**：`http://127.0.0.1:18080`（演示工作台直达：`http://127.0.0.1:18080/demo.html?view=desk`）。

---

## 三、功能使用说明

### 【功能 1：登录与免登录体验】

**功能说明**：支持管理员、教师、学生统一账号登录，同时提供一键「免登录体验」入口浏览 Solar Wind 教学工作台。

**操作步骤**：
1. 打开系统首页，点击「账号登录」输入账号和密码进入对应角色工作台。
2. 如需快速体验完整视觉与交互流程，直接点击「免登录体验」进入演示工作台。

**操作截图**：

![Solar Wind 登录页](docs/screenshots/01-login-solarwind.png)

---

### 【功能 2：教师工作台与教学管理】

**功能说明**：教师登录后进入 Solar Wind 风格工作台，可一览课程总数、题库数量、选课人次、开课活跃度与本周考试日历，并通过快捷入口直达建课、题库、试卷、考试、阅卷与智能备课。

**操作步骤**：
1. 点击左侧导航栏任意菜单图标（侧边栏自动平滑展开显示完整菜单名称）切换业务模块。
2. 在「课程管理」点击「新建课程」创建课程，进入课程详情维护章节知识点、教学班与邀请码。
3. 在「题库管理」「试卷中心」「考试管理」依次完成录题、组卷与发布考试。

**操作截图**：

![演示工作台与教师视图](docs/screenshots/02-demo-workspace.png)

---

### 【功能 3：全角色居中 AI 智能助手】

**功能说明**：点击左侧栏顶部的流光 AI 球，即可在屏幕中央弹出统一 AI 智能助手。助手真正调用大模型理解自然语言需求，并可在权限范围内直接执行创建课程、添加章节、建班、建题库、管理账号等系统操作。

**操作步骤**：
1. 点击左侧栏「AI 助手」按钮打开居中弹窗；如需临时更换模型接口，可点击右上角「API 设置」填写 Base URL、API Key 与模型名（留空默认使用后端 `.env` 配置）。
2. 直接输入自然语言指令（例如教师输入「帮我创建一个新课程 C语言程序设计」，管理员输入「创建一个教师账号 账号名为teacher01 密码为Teacher@2026」）。
3. 助手理解需求后给出回复并自动执行对应后端接口，下方展示绿色 `✓` 执行回执与直达按钮。

**操作截图**：

![AI 智能助手](docs/screenshots/solar/assistant.jpg)

---

### 【功能 4：管理员 AI 网关监控与账号管理】

**功能说明**：教务管理员可在「账号管理」维护全校师生账号，并在「模型与用量」实时查看 AI 调用成功率、Token 消耗、预算占用与逐笔审计日志。

**操作步骤**：
1. 使用管理员账号 `admin` 登录，进入「账号管理」新增教师与学生账号。
2. 进入「模型与用量」切换近 1 天 / 7 天 / 30 天维度，监控 AI 供应商健康状态与费用核销。

**操作截图**：

![管理中心模型与用量](docs/screenshots/04-admin-ai-gateway.png)

---

### 【功能 5：主观题 AI 辅助阅卷与学生在线作答】

**功能说明**：教师可在「阅卷工作台」按题或按卷批阅主观题并参考 AI 评分建议；学生可在「学习空间」限时作答、查看成绩并在「错题本」复盘薄弱知识点。

**操作截图**：

![教师端阅卷工作台](docs/screenshots/solar/grading.jpg)

![学生端学习空间](docs/screenshots/solar/student.jpg)

---

## 四、常见问题（FAQ）

| 问题 | 解答 |
| --- | --- |
| 创建账号时提示密码不符合要求怎么办？ | 系统安全策略要求密码长度至少 10 位，建议包含大小写字母、数字及特殊字符（如 `Teacher@2026`）。 |
| AI 助手为什么提示当前角色无权创建课程？ | 建课属于教师业务权限（`course.manage`），请先由管理员创建教师账号，再用教师账号登录后让 AI 建课。 |
| 考试中途不小心刷新或断网了怎么办？ | 系统会自动实时暂存每一道已作答题目，重新打开考试页面即可从断点继续作答，不会丢失已填内容。 |
| 侧边栏收起后怎么快速看到文字名称？ | 点击侧边栏任意菜单图标或右上角展开箭头，侧边栏即会自动展开显示完整名称。 |

</details>
