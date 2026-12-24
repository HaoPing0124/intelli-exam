# 智考云（IntelliExam）智能在线考试与教学评估平台

> 基于 **Spring Boot 4 + Vue 3 + Solar Wind 视觉系统 + 大模型网关（DeepSeek / OpenAI 兼容）** 的全栈在线考试、AI 辅助出题、智能评阅与教学分析平台。
>

---

## 目录

- [项目简介](#项目简介)
- [界面预览](#界面预览)
- [核心功能](#核心功能)
- [技术栈](#技术栈)
- [目录结构](#目录结构)
- [架构流程图](#架构流程图)
- [本地运行步骤](#本地运行步骤)
- [配置说明](#配置说明)

---

## 项目简介

**智考云（IntelliExam）** 面向高校与教学团队，覆盖「**课程与教学班管理 → 题库版本控制 → 智能组卷与策略发布 → 在线防作弊作答与事务投递 → 客观自动判分与主观 AI 辅助评阅 → 错题本与学情分析**」全生命周期闭环。系统内置 **统一居中悬浮 AI 助手**，支持通过自然语言理解直接完成建课、加知识点章节、建班、建题库与账号管理等核心业务操作，并支持接入 DeepSeek 或任意 OpenAI 兼容大模型接口。

---

## 界面预览

### 1.登录页（支持免登录交互体验）

![登录页](docs/screenshots/01-login-solarwind.png)

### 2. 演示账号 / 教师工作台

![工作台](docs/screenshots/02-demo-workspace.png)

### 3. AI 助手（真实大模型对话 + 系统指令执行）

![居中 AI 助手](docs/screenshots/03-ai-assistant-centered.png)

### 4. 管理中心 · AI 网关与配额监控

![管理中心 AI 网关](docs/screenshots/04-admin-ai-gateway.png)

---

## 核心功能

- **多角色 RBAC 体系**：管理员（账号管理、系统配置、AI 网关配额与日志审计）、教师（课程、教学班、知识点、题库、试卷、考试发布、阅卷与成绩分析）、学生（加入教学班、在线作答、交卷回执、自动错题本与再练）。
- **Solar Wind 晴空统一界面**：教师端与免登录演示工作台保持一致的交互布局、60fps 自适应折叠侧边栏与晴空光照视觉系统。
- **居中悬浮 AI 智能助手**：自动检测后端 `.env` 配置的 `DEEPSEEK_API_KEY` / `AI_API_KEY`（同时支持在弹窗右上角随时切换自定义 Base URL / Key / 模型名），支持自然语言对话并解析执行建课、建章节、建班、建题库、建账号等操作，消息自动滚动跟随。
- **高可靠在线考试闭环**：基于 Flyway（`V1`–`V15`）演进的 46 张关系表、Outbox 事件投递表与 RabbitMQ 异步解耦，保障交卷幂等、自动判分、成绩复核与审计追溯。

---

## 技术栈

| 层级 | 核心技术与版本 | 说明 |
| :--- | :--- | :--- |
| **前端框架** | Vue `3.5.47` · TypeScript `5.9.3` · Vite `8.4.4` | 响应式 SPA 与 Solar Wind 样式体系 |
| **UI 与可视化** | Element Plus `2.14.9` · Pinia `4.1.1` · Vue Router `4.6.5` · ECharts `6.1.0` · TipTap `3.35.2` · `@phosphor-icons/vue` `2.2.1` | 表单组件、状态管理、图表与富文本题干 |
| **后端框架** | Java `21` · Spring Boot `4.2.1` · Maven 多模块（11 模块） | 分层模块化单体，Spring Security JWT 鉴权、Spring JDBC |
| **AI 能力层** | Spring AI OpenAI · `ModelGateway` · `SmartChatController` | 统一大模型网关，默认兼容 DeepSeek (`deepseek-chat`) 与 OpenAI 协议 |
| **数据与存储** | MySQL `8.4.11`（`utf8mb4` / InnoDB）· Flyway（`V1`–`V15`） | 46 张核心业务表与自动化版本迁移 |
| **缓存与消息** | Redis `8.2.2-alpine` · RabbitMQ `4.4.2` | 会话缓存、限流配额、异步判分与事件通知 |
| **对象存储与代理** | SeaweedFS `4.58`（S3 兼容）· Nginx | 教材/附件对象存储与统一反代入口（`:18080`） |

---

## 目录结构

```text
intelli-exam/
├── backend/                     # Spring Boot 4 / Java 21 多模块后端（Maven）
│   ├── exam-common/             # 公共响应模型、异常码、工具类
│   ├── exam-security/           # JWT 认证、RBAC 权限拦截与安全配置
│   ├── exam-system/             # 用户、角色、系统配置、通知与操作日志
│   ├── exam-course/             # 课程、教学班、邀请码与知识点树
│   ├── exam-question/           # 题库、多版本题目、选项与批量导入
│   ├── exam-paper/              # 试卷版本、大题结构、组卷规则
│   ├── exam-examination/        # 考试发布、候选人名单、作答会话与防作弊事件
│   ├── exam-grading/            # 客观自动判分、主观评阅与成绩复核
│   ├── exam-analysis/           # 考试统计、错题本与巩固练习
│   ├── exam-ai/                 # ModelGateway、SmartChatController、教材切片与 AI 报告
│   └── exam-boot/               # 启动入口与 Flyway 数据库迁移脚本（V1–V15）
├── frontend/                    # Vue 3 + Vite + TypeScript 前端工程
│   ├── public/demo.html         # 免登录 Solar Wind 交互式演示工作台
│   └── src/
│       ├── api/                 # Axios 接口封装
│       ├── components/          # WorkSpace、UnifiedAiModal（居中AI助手）等核心组件
│       ├── solar/               # Solar Wind 动态光照与登录页样式
│       ├── stores/              # Pinia 认证与全局状态
│       ├── styles/              # 设计令牌与全局主题样式
│       └── views/               # 登录页、管理端、教师端、学生端页面
├── deploy/                      # Docker Compose 编排与环境配置模板
│   ├── compose.yaml             # 一键完整启动编排（含前后端与中间件）
│   ├── compose.deepseek.yaml    # DeepSeek 模型网关覆盖配置
│   ├── infra.yaml               # 仅基础设施编排（MySQL/Redis/RabbitMQ/SeaweedFS）
│   └── ai-provider.example.yml  # AI 供应商配置示例
├── docs/screenshots/            # README 展示截图资源
├── .env.example                 # 环境变量模板（复制为 .env 后填入 API Key）
└── README.md                    # 项目说明文档
```

---

## 架构流程图

### 1. 系统整体分层架构

```mermaid
flowchart TB
    subgraph Client["客户端层（Browser）"]
        Web["Vue 3 + Element Plus + Solar Wind UI<br/>(登录页 / 演示工作台 / 教师端 / 学生端 / 管理端)"]
        Modal["UnifiedAiModal 居中悬浮 AI 助手"]
    end

    subgraph Proxy["接入代理层"]
        Nginx["Nginx 反向代理 (:18080)<br/>静态资源分发 & /api/v1 转发"]
    end

    subgraph App["应用服务层（Spring Boot 4.2.1 · Java 21）"]
        Sec["exam-security<br/>JWT 认证 / RBAC"]
        Core["业务领域模块<br/>system · course · question · paper · examination · grading · analysis"]
        AI["exam-ai<br/>SmartChatController · ModelGateway · Quota"]
    end

    subgraph Infra["数据与基础设施层"]
        MySQL[("MySQL 8.4<br/>Flyway V1–V15")]
        Redis[("Redis 8.2<br/>缓存 / 会话 / 限流")]
        MQ[("RabbitMQ 4.4<br/>异步事件 / 评阅队列")]
        S3[("SeaweedFS 4.58<br/>S3 教材与附件存储")]
    end

    subgraph LLM["外部大模型服务"]
        DeepSeek["DeepSeek API / OpenAI 兼容接口"]
    end

    Web --> Nginx
    Modal --> Nginx
    Nginx --> Sec --> Core
    Nginx --> Sec --> AI
    Core --> MySQL
    Core --> Redis
    Core --> MQ
    Core --> S3
    AI --> MySQL
    AI --> Redis
    AI --> DeepSeek
```

### 2. 核心业务与 AI 助手交互流程

```mermaid
sequenceDiagram
    actor U as 教师 / 管理员 / 学生
    participant UI as 前端工作台 & 居中 AI 助手
    participant API as Spring Boot 后端 (/api/v1)
    participant GW as ModelGateway (DeepSeek)
    participant DB as MySQL / Redis / RabbitMQ

    U->>UI: 输入自然语言指令（如：创建新课程 C语言）
    UI->>API: POST /api/v1/ai/chat（携带会话历史与上下文）
    API->>GW: 调用大模型理解意图并生成结构化动作
    GW-->>API: 返回自然语言回复 + 动作指令
    API-->>UI: 返回回复内容与可执行操作
    UI->>API: 自动调用对应业务接口（如 POST /api/v1/courses）
    API->>DB: 写入 MySQL 并记录操作审计日志
    DB-->>API: 事务提交成功
    API-->>UI: 返回执行回执与快捷跳转路由
    UI-->>U: 居中窗口自动滚动展示回复、绿色回执与跳转按钮
```

---

## 本地运行步骤

### 方式一：Docker Compose 一键启动（推荐）

**前置要求**：已安装 Docker Desktop（或 Docker Engine + Compose v2）。

1. **克隆仓库并进入项目目录**

```bash
git clone https://github.com/HaoPing0124/intelli-exam.git
cd intelli-exam
```

2. **创建环境变量文件并配置 AI Key**

```bash
# Windows (CMD)
copy .env.example .env

# macOS / Linux / Git Bash
cp .env.example .env
```

编辑根目录 `.env`，填入你的 `DEEPSEEK_API_KEY`（或 `AI_API_KEY`）。

3. **启动全套服务**

```bash
docker compose --env-file .env -f deploy/compose.yaml build --no-cache web
docker compose --env-file .env -f deploy/compose.yaml up -d web
```

4. **访问系统**
- 主入口（登录页 & 全部业务端）：`http://127.0.0.1:18080`
- 免登录 Solar Wind 演示工作台：`http://127.0.0.1:18080/demo.html?view=desk`（也可直接在登录页点击「免登录体验」）
- 后端健康检查：`http://127.0.0.1:18080/api/v1/health`

---

### 方式二：前后端源码本地开发启动

**前置要求**：JDK `21`、Maven `3.9+`、Node.js `24.x`（`>=24.24 <25`）、Docker。

1. **仅启动底层中间件**

```bash
docker compose -f deploy/infra.yaml up -d
```

2. **启动后端服务（默认端口 `8080`）**

```bash
cd backend
mvn -pl exam-boot -am spring-boot:run
```

3. **启动前端开发服务器（默认端口 `5173`）**

```bash
cd frontend
npm install
npm run dev
```

---

## 配置说明

### 1. 环境变量（根目录 `.env`）

项目通过根目录 `.env` 文件统一管理敏感凭证（`.env` 已加入 `.gitignore`，不会被提交到 Git 仓库）：

| 变量名 | 默认值 / 示例 | 说明 |
| :--- | :--- | :--- |
| `DEEPSEEK_API_KEY` | `sk-xxxxxxxx` | DeepSeek API Key（与 `AI_API_KEY` 二选一，后端自动识别） |
| `AI_API_KEY` | `sk-xxxxxxxx` | 通用 OpenAI 兼容接口密钥（若未填 `DEEPSEEK_API_KEY` 则读取此项） |
| `AI_BASE_URL` | `https://api.deepseek.com` | 大模型服务 Base URL，可替换为任意 OpenAI 兼容网关 |
| `AI_MODEL` | `deepseek-chat` | 默认对话与任务解析模型名称 |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://mysql:3306/intelli_exam` | MySQL 数据库连接地址 |
| `SPRING_DATASOURCE_USERNAME` | `intelli` | MySQL 用户名 |
| `SPRING_DATASOURCE_PASSWORD` | `intelli_pass` | MySQL 密码 |
| `SPRING_DATA_REDIS_HOST` | `redis` | Redis 主机地址 |
| `SPRING_RABBITMQ_HOST` | `rabbitmq` | RabbitMQ 主机地址 |
| `JWT_SECRET` | （随机高强度字符串） | JWT 签发与校验密钥，生产部署请务必修改 |

### 2. AI 助手前端运行时覆盖配置

若未在 `.env` 中配置后端密钥，或希望临时切换其他模型供应商，可直接点击居中 AI 助手弹窗右上角的 **「API 设置」**，填写 `API Base URL`、`模型名称` 与 `API Key`（仅保存在当前浏览器 `localStorage`，留空即自动回退使用后端 `.env` 配置）。

### 3. 测试数据与纯净重置

- 仓库默认通过 `.gitignore` 排除了 `.env`、本地编译产物及持久化数据卷，不会上传本地测试创建的账号与课程记录。
- 如需彻底清空本地 Docker 测试数据并重新初始化纯净数据库，可执行：

```bash
docker compose -f deploy/compose.yaml down -v
docker compose -f deploy/compose.yaml up -d --build
```
