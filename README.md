# 智考云 IntelliExam

面向高校课程的在线考试与智能题库系统。教师从课程题库组卷、发布考试并签认主观题得分，学生在线作答、查分和重练错题，教务管理员负责账号、权限与用量审计。**不配置大模型也能完成一场考试。**

## Solar Wind 前端预览

本分支提供独立的教师端交互原型，使用模拟数据。正式考试系统仍使用原有界面，见[正式系统截图](#正式系统截图)。

[原型源码和说明](prototypes/solar-wind/) · [离线页面](prototypes/solar-wind/public/index.html) · [技术栈](#技术栈) · [安装与运行](#安装与运行)

打开离线页面链接，点击 GitHub 的 **Download raw file** 下载 HTML，用浏览器打开后选择「免登录体验」。无需启动后端，请勿输入真实账号或密码。

**湖畔与流光**　上图是可触发水波的湖畔，下面是蓝青与珊瑚色交叠的流光。每行左侧为桌面端，右侧为手机端。

[![Solar Wind 湖畔和流光登录页的桌面与手机布局](prototypes/solar-wind/IntelliExam-Compare.jpg)](prototypes/solar-wind/IntelliExam-Compare.jpg)

**教师工作台**　桌面端把阅卷进度与考试日历并排展示。手机端优先展示课程和四项统计，日历移到下方。

| 桌面端 | 手机端 |
| --- | --- |
| [![桌面工作台中的数据结构与算法课程、阅卷进度和考试日历](prototypes/solar-wind/showcase/C-Desktop.jpg)](prototypes/solar-wind/showcase/C-Desktop.jpg) | [![手机工作台中的课程、统计、日历和底部导航](prototypes/solar-wind/showcase/C-Phone.jpg)](prototypes/solar-wind/showcase/C-Phone.jpg) |

<details>
<summary>展开查看两种账号登录面板</summary>

湖畔将表单放在右侧，保留左侧湖景。流光将表单居中，背景虚化，突出输入区域。

[![湖畔的侧边登录面板与流光的居中登录面板](prototypes/solar-wind/IntelliExam-Forms.jpg)](prototypes/solar-wind/IntelliExam-Forms.jpg)

</details>

<a id="项目截图"></a>

## 正式系统截图

[![智考云登录页，支持教务管理、任课教师和在校学生三种身份](docs/screenshots/login.png)](docs/screenshots/login.png)

**学生作答**　左下角的「本题已保存」表示这一题的答案已写入服务器。右侧仍可交卷，整份答卷是否提交成功要看交卷回执。

[![学生正在完成 Java 引用类型选择题，页面显示剩余时间、答题卡和保存状态](docs/screenshots/student-attempt.png)](docs/screenshots/student-attempt.png)

| 教师 · 课程助手 | 教师 · 辅助阅卷 |
| --- | --- |
| [![课程改名和新增章节的确认卡](docs/screenshots/teacher-courses-r14.png)](docs/screenshots/teacher-courses-r14.png) | [![快速排序简答题的采分点、原文位置和建议分](docs/screenshots/teacher-grading-r19.png)](docs/screenshots/teacher-grading-r19.png) |
| 核对课程、改动和可见范围，再确认执行。 | 点击「定位原文」核对证据，教师独立给分。 |
| **教师 · 成绩分析** | **学生 · 错题复习** |
| [![公布后的分数分布、题型得分率和试题表现](docs/screenshots/teacher-results.png)](docs/screenshots/teacher-results.png) | [![学生查看原考得分、重练安排和自己的错题笔记](docs/screenshots/student-review.png)](docs/screenshots/student-review.png) |
| 从题型得分率下钻到单题表现，决定下次讲评的重点。 | 查看已开放的解析，记录错因，按计划重练。 |
| **教务 · 运行总览** | **教务 · 模型与用量** |
| [![管理员查看账号、会话及角色分布](docs/screenshots/admin-overview.png)](docs/screenshots/admin-overview.png) | [![模型请求成功率、Token 趋势、预算和调用审计](docs/screenshots/admin-ai-usage.png)](docs/screenshots/admin-ai-usage.png) |
| 核对启用账号、会话和角色分布。 | 追踪调用、预算占用、失败原因和待核对费用。 |

点击截图可看原图。登录、教务、课程助手和辅助阅卷页面使用模拟接口数据，学生作答、成绩分析和错题复习来自隔离环境的 Chromium 回归。不同截图展示不同场次，画面中的人数、费用和得分仅供演示。

[技术栈](#技术栈) · [系统架构](#系统架构) · [安装与运行](#安装与运行) · [课堂演示](#课堂演示) · [组卷实验](#组卷实验) · [交卷与阅卷](#交卷与阅卷) · [AI 能力与数据边界](#ai-能力与数据边界) · [测试与复现](#测试与复现)

## 技术栈

| 技术层 | 主要依赖 | 在项目中解决的问题 |
| --- | --- | --- |
| 前端应用 | Vue 3.5、TypeScript 5.9、Vite 8.4、Pinia 4、Vue Router 4 | 一套前端按身份提供工作台。考试页单独展示计时、保存状态和答题卡。 |
| 编辑与可视化 | Element Plus、Tiptap 3、DOMPurify、SortableJS、ECharts 6 | 富文本出题、内容清理、试题排序、分数分布和知识点分析。 |
| 后端服务 | Java 21、Spring Boot 4.2.1、Spring Security、JWT、WebSocket | 身份与会话校验、课程权限、业务事务和监考消息。 |
| 数据与文件 | MySQL 8.4、Flyway、Spring JDBC、MyBatis-Plus、SeaweedFS 4.58 | 保存题目版本、答卷与成绩。私有附件经 S3 接口存取。 |
| 缓存与消息 | Redis 8.2、Caffeine、RabbitMQ 4.4 | 会话和限流、可选的两级卷面缓存，以及异步判分和统计。 |
| 组卷与文档 | Choco Solver 6.0.4、遗传算法、Apache POI、PDFBox | 约束求解、试卷质量优化、Excel 导入导出与 Word/PDF 解析。 |
| AI 服务 | Spring AI 2.1.1、统一模型网关、可选 DeepSeek | 课件检索、出题草稿、组卷需求解析、操作助手、辅助阅卷和学情报告。 |
| 部署与验证 | Docker Compose、Nginx、Actuator、Prometheus、JUnit、Vitest、Playwright | 同源访问、健康检查、指标采集、接口和真实浏览器回归。 |

版本以 [前端依赖清单](frontend/package.json)、[锁文件](frontend/package-lock.json)、[后端父工程](backend/pom.xml)、各模块 POM 和 [基础服务定义](deploy/infra.yaml) 为准。

## 系统架构

前端是一个 Vue 单页应用。后端采用**模块化单体**，11 个 Maven 模块由 `exam-boot` 组合成一个可运行的 JAR。课程是业务授权边界，服务端逐次检查身份、操作权限和目标资源所属课程。浏览器隐藏菜单只改善操作体验。

```mermaid
flowchart TB
    U["管理员 · 任课教师 · 学生"] --> W["Nginx 托管 Vue 页面"]
    W -->|"REST 与 WebSocket"| B["Spring Boot · exam-boot"]
    B --> D[("MySQL · 题目版本、答卷、回执")]
    B --> R[("Redis · 会话、限流、可选卷面缓存")]
    B --> S["SeaweedFS · 私有附件"]
    B -->|"投递已提交的事件"| Q["RabbitMQ"]
    Q -->|"判分与统计消费者"| B
    B -->|"授权检查与费用预占"| A["统一 AI 网关 · exam-ai"]
    A -.-> M["可选模型服务"]
```

图中展示容器部署时的请求方向。AI 网关、消息投递器和消费者都在同一个后端进程内。开发环境由 Vite 代理 `/api` 到本地后端。

| 源码模块 | 主要职责 |
| --- | --- |
| [exam-common](backend/exam-common) · [exam-security](backend/exam-security) · [exam-system](backend/exam-system) | 通用响应、数据访问、登录与会话撤销、账号、菜单和审计 |
| [exam-course](backend/exam-course) · [exam-question](backend/exam-question) | 任课范围、班级与名单、知识点树、题目版本、审核与附件 |
| [exam-paper](backend/exam-paper) · [exam-examination](backend/exam-examination) | 库存预检、组卷与验卷、冻结版本、考试发布、个人截止时间和收卷 |
| [exam-grading](backend/exam-grading) · [exam-analysis](backend/exam-analysis) | 自动判分、人工签认、改分影响预览、成绩公布、统计和错题复习 |
| [exam-ai](backend/exam-ai) · [exam-boot](backend/exam-boot) | AI 工作流与模型治理、应用启动、数据库迁移、事件投递与消费 |

**数据如何隔离？** 试卷冻结时固定题目版本，发布考试时确定考生名单和策略。后续修订题库不会改写旧卷。可选的学生卷缓存只存共享卷面，不存标准答案、评分表、个人作答或授权结果。`PAPER_CACHE_MODE` 默认值为 `OFF`，也支持 `REDIS` 和 `TWO_LEVEL`。详见[缓存与权限设计](docs/06/r15.md)。

## 安装与运行

先选择一种启动方式。下面的命令使用 Bash，Windows 可在 WSL 中执行。首次构建需要联网下载镜像和依赖。

| | 容器整套启动 | 前后端分开开发 |
| --- | --- | --- |
| 适合 | 演示完整应用 | 改代码、看日志、调试接口 |
| 共同准备 | Git、Python 3.12、Docker、支持 `include` 的 Compose v2.20+ | 同左 |
| 额外工具 | JDK 和 Node 由构建镜像提供 | JDK 21（含 `javac`）、Node.js 24.24.x 或更高的 24.x、npm |
| 私有配置 | `.env` | `.env.dev`，使用隔离测试库 |
| 网页 | [127.0.0.1:18080](http://127.0.0.1:18080) | [127.0.0.1:5173](http://127.0.0.1:5173) |
| 接口 | Nginx 转发 `/api/` | API `18085`，管理端口 `19085` |

### 获取代码

```bash
git clone --branch feature/exam https://github.com/HaoPing0124/intelli-exam.git
cd intelli-exam
docker compose version
```

后续各组命令均从仓库根目录执行。已有代码时先用 `git status -sb` 检查本地修改。配置生成脚本只创建新文件，遇到已有配置会退出并保留原值。

### 方式一 · Docker Compose

```bash
python3 scripts/init_env.py
docker compose --env-file .env -f deploy/compose.yaml config --quiet
docker compose --env-file .env -f deploy/compose.yaml up -d --build --wait
docker compose --env-file .env -f deploy/compose.yaml ps
curl -fsS http://127.0.0.1:18080/api/v1/health
```

打开 [http://127.0.0.1:18080](http://127.0.0.1:18080)。空库首次启动会执行 [Flyway 迁移](backend/exam-boot/src/main/resources/db/migration) 并初始化管理员。选择「教务管理」，账号为 `admin`，初始密码从本机 `.env` 的 `BOOTSTRAP_PASSWORD` 字段读取。**投屏前先完成登录，不要展示配置文件。** 数据库初始化后，修改引导密码不会重置已有账号。

仅 Nginx 的回环端口对宿主机开放。更改 `WEB_PORT` 时同步调整 `ALLOWED_ORIGINS`。外部访问需另行配置 HTTPS、域名和受信来源。

```bash
# 查看后端和反向代理日志，分享前先脱敏
docker compose --env-file .env -f deploy/compose.yaml logs --tail=80 app web

# 停止服务，保留数据卷
docker compose --env-file .env -f deploy/compose.yaml stop
```

### 方式二 · 本地开发

先按 `frontend/.nvmrc` 准备 Node.js，Maven 使用仓库自带的 Wrapper。开发配置默认把 MySQL、Redis、RabbitMQ 和 S3 分别映射到 `13385`、`16385`、`15685` 和 `18335`。

```bash
python3 scripts/init_env.py --dev
python3 -m venv .venv
.venv/bin/python -m pip install -r tests/requirements.txt
python3 scripts/dev.py infra
(cd backend && ./mvnw -B -ntp verify)
(cd frontend && npm ci)
```

打开两个终端，分别执行以下命令。

```bash
# 终端一
python3 scripts/dev.py server
```

```bash
# 终端二
python3 scripts/dev.py ui
```

访问 [开发工作台](http://127.0.0.1:5173)，首次管理员密码取自 `.env.dev`。检查 [API 健康状态](http://127.0.0.1:18085/api/v1/health) 和 [开发环境接口文档](http://127.0.0.1:18085/swagger-ui/index.html)。停止时先在两个终端按 Ctrl+C，再执行 `python3 scripts/dev.py stop`。详见[本地环境指南](docs/07/local.md)。

## 课堂演示

用一份 **10 分的 Java 随堂测验** 串起三个角色。建议课前在隔离环境建好测试账号、课程、班级和试卷，用不同的浏览器配置文件分别登录教师和学生。准备一份已收卷、待签认的答卷，现场就不用等待考试结束。

| 顺序 | 操作 | 可以现场验证的结果 |
| --- | --- | --- |
| 1. 教务准备 | 在 `/admin/users` 创建教师和学生账号，分配相应角色 | 学生访问管理员页面被拒绝 |
| 2. 教师命题 | 在 `/teach` 建课、建班并加入学生。进入 `/teach/banks`，创建并审核一道 5 分单选题和一道 5 分简答题 | 题库中有已审核版本。单选题问「哪一种是 Java 的引用类型」，简答题问「类和对象有什么关系」 |
| 3. 组卷开考 | 在 `/teach/papers` 手工选题并冻结，在 `/teach/exams` 选择班级、设置时间、及格线和答案开放策略，再发布 | 冻结卷的总分为 10 分，学生只能进入本人有资格参加的场次 |
| 4. 学生作答 | 从 `/study` 进入，选择答案，等到「本题已保存」后刷新，再完成简答题并交卷 | 刷新后能恢复已保存的选项，交卷后能看到回执 |
| 5. 教师签认 | 收卷后在 `/teach/grading` 查看原文和采分点，独立输入分数，完成签认后公布 | 未处理完有效答卷和缺考记录时，服务端拒绝公布 |
| 6. 反馈与复习 | 教师在 `/teach/results` 查看试题表现，学生在 `/study/results` 查分，再到 `/study/review` 重练错题 | 例题中单选 0 分、简答 5 分，公布成绩为 5/10。重练不改原考成绩 |

演示脚本见 [grading.spec.ts](frontend/e2e/grading.spec.ts)。若课堂没有网络，直接用上方截图讲解。作答页是另一场四题测验，成绩分析与错题页才对应这份两题示例。

## 组卷实验

教师既可以手工选题，也可以按题型、分数、难度、知识点配额和必选题等条件生成草稿。自然语言输入先转成可编辑的组卷规则，服务端再检查已审核库存。

以 [R17 实验](docs/06/r17.md) 为例，从 264 道合成题中选出 **42 题、100 分**。分值构成为单选 20×2、多选 10×3、判断 10×1、简答 2×10。

1. **先找可行解。** 分层抽样和 Choco Solver 处理题量、必选、排除、硬性难度和最低配额。
2. **再优化目标。** 可选遗传算法以合法规则卷为起点，尝试降低难度偏差、知识点分布偏差、曝光和重复等加权损失。
3. **独立验卷。** [Examiner](backend/exam-paper/src/main/java/cn/intelliexam/paper/Examiner.java) 核对题目版本、原题去重和各项约束。教师检查草稿后另行冻结。

以下数据来自[实验汇总](tests/performance/r17/r17-summary.csv)，每种算法在每个场景各跑 20 个种子。软目标允许难度比例有偏差，硬约束要求易、中、难恰好为 13、21、8 题。

| 方法 | 软目标平均总损失 ↓ | 软目标耗时中位数 | 硬约束下通过验卷 |
| --- | ---: | ---: | ---: |
| 一次随机抽样 | 0.19213 | 0.732 ms | 0 / 20 |
| 分层规则求解 | 0.22366 | 8.487 ms | 20 / 20 |
| 规则卷加遗传优化 | 0.07173 | 194.929 ms | 20 / 20 |

在这组库存与权重下，遗传优化得到的平均总损失最低，耗时也最长。课堂上可以把难度从软目标切成硬约束，观察为什么「抽够 42 题」仍可能验卷失败。实验计时只覆盖 Java 进程内的组卷与验卷，不代表线上响应时间。

## 交卷与阅卷

**学生连续点击两次交卷，会出现两份成绩吗？** 同一次作答只有一张交卷回执。这里有三条容易混淆的记录。

| 记录 | 什么时候产生 | 解决的问题 |
| --- | --- | --- |
| 单题答案版本 | 保存答案时 | 服务端核对设备代次和预期版本。旧标签页提交过期答案会收到冲突提示，避免覆盖新答案。 |
| 交卷回执 | 整份答卷收卷时 | 服务端按截止时间处理主动交卷和超时收卷。状态变更、回执与待投递事件在同一事务内落库，已收卷的有效重试返回原回执。 |
| 教师签认与公布记录 | 主观题评分、成绩公布时 | 教师核对采分点并签认。更正成绩要预览影响、记录原因，成绩和答案解析分别控制开放时间。 |

[Submission](backend/exam-examination/src/main/java/cn/intelliexam/examination/Submission.java) 把待判分事件写入 `outbox_event`。[EventRelay](backend/exam-boot/src/main/java/cn/intelliexam/delivery/EventRelay.java) 在事务提交后经 RabbitMQ 投递，[Consumers](backend/exam-boot/src/main/java/cn/intelliexam/delivery/Consumers.java) 按事件去重并处理判分与统计。学生拿到回执时，判分或教师签认仍可能在进行中。

实时监考通过 WebSocket 展示进度和异常，断线后可补拉消息。切屏默认只提醒。教师可在发布前显式选择累计达到阈值自动交卷，规则会在考试须知中展示。这是与 R21 原文的[已记录差异](docs/decisions/002-switch-policy.md)。单次失焦不能直接认定为作弊。

### 关键接口

以下路径统一加前缀 `/api/v1`，请求体、认证与响应以 [OpenAPI 契约](docs/04/openapi.json) 为准。

| 方法与路径 | 作用 |
| --- | --- |
| `POST /papers/generate` · `POST /papers/{id}/publish` | 生成组卷草稿，确认后冻结指定试卷版本 |
| `POST /exams/{id}/publish` · `POST /exams/{id}/attempts` | 发布考试，学生按资格进入场次 |
| `PUT /attempts/{id}/answers/{itemId}` | 保存单题，携带 `X-Attempt-Generation` 和答案版本 |
| `POST /attempts/{id}/submit` | 提交答卷，携带 `Idempotency-Key`，返回交卷回执 |
| `POST /grading/exams/{examId}/items/{itemId}/rubric-advice` | 对待评简答题请求分项建议 |
| `POST /grading/{answerId}` · `POST /exams/{id}/publish-scores` | 教师评分和成绩公布，分别校验权限与状态 |

## AI 能力与数据边界

所有模型调用经过 [统一 AI 网关](backend/exam-ai/src/main/java/cn/intelliexam/ai/gateway)。网关按数据类型选取允许使用的供应商，并在系统、课程、用户和供应商维度检查配额。调用前预占费用，返回后按用量核销，费用未知的记录保留待核对。管理员可在 `/admin/ai` 查看。

| 场景 | 模型提供什么 | 服务端和教师负责什么 |
| --- | --- | --- |
| 课件检索与出题（R18、R10） | 依据授权课件片段生成单选、多选、判断或简答草稿 | 复查课件权限和引文，校验题型与答案结构，教师审核后入库 |
| 自然语言组卷（R11） | 从描述中提取题型、数量、难度和知识点 | 标出歧义和库存缺口，按确定的规则组卷并验卷 |
| 学情报告（R12） | 组织指标解读和学习建议 | 服务端按指标 ID 填入数字，按授权范围和统计版本隔离缓存 |
| 页内操作助手（R14） | 提议建课、改名、调整章节、建立空班或空题库等白名单动作 | 后端复查范围和版本。多动作先展示确认卡，5 分钟内有效。同一消息重试只执行一次，失败整笔回滚 |
| 采分点辅助阅卷（R19） | 给出原文证据、逐项建议分和复核提示 | 后端检查引文位置、分项上限、扣分去重及合计。无效建议转人工，教师独立输入最终分并签认 |

**如何验证教师保留最终决定权？** 在[合成答卷联调](tests/live/ai_workflows.py)中，学生写下「对象是类的实例」。AI 给出 2 分建议，此时评分历史仍为空，提前公布返回 HTTP 409。测试让教师刻意签认 1 分，评分历史只记录 1 分。这个用例验证写入权限，评分准确率还需要独立盲评或双评仲裁样本。

### 可选接入 DeepSeek

无密钥时可用普通课程表单和人工阅卷。课堂展示 AI 流程可优先使用[本机模拟模型](docs/06/r14-r19.md)，无需联网付费。需要外部模型时，通过受保护的后端运行环境注入 `DEEPSEEK_API_KEY`，再叠加供应商配置。

```bash
docker compose --env-file .env -f deploy/compose.yaml -f deploy/compose.deepseek.yaml config --quiet
docker compose --env-file .env -f deploy/compose.yaml -f deploy/compose.deepseek.yaml up -d --build --wait
```

默认配置使用 `deepseek-flash`，允许指令、教学材料与统计。对外发送脱敏答卷还须机构授权，并显式允许 `ANONYMOUS_ANSWER`。自由文本仍可能含个人信息。真实调用会产生费用，密钥禁止写入前端、截图或 Git。

## 测试与复现

在本地开发环境中运行。接口和浏览器测试会创建账号、课程及答卷，只连接隔离测试库。

```bash
(cd backend && ./mvnw -B -ntp verify)
(cd frontend && npm run lint && npm run typecheck && npm test && npm run build)
python3 tests/performance/r17/check.py
```

启动开发后端和前端，再从第三个终端执行以下命令。默认浏览器项目使用 Chrome 和 Edge，仅装有 Chromium 时可设置 `PLAYWRIGHT_CHROMIUM_EXECUTABLE` 指向可执行文件。

```bash
.venv/bin/python scripts/dev.py contract
.venv/bin/python scripts/dev.py api
python3 scripts/dev.py e2e
```

[2026-12-20 隔离回归记录](docs/progress.md)中，JUnit 通过 157 项、跳过 4 项可选测试，Vitest 通过 42 项。无模型与模拟模型两种配置合计覆盖 70 项不同接口用例和 13 项不同 Chromium 用例。只运行无模型配置会跳过依赖模型的场景。

[后端行覆盖率](docs/06/coverage.md)在仅运行 JUnit 时为 43.98%，合并同版本接口与浏览器执行数据后为 91.72%。目标并发压测、生产部署和独立盲评仍需各自的验证。

### 常见问题

| 现象 | 排查顺序 |
| --- | --- |
| 页面打不开或返回 502 | 检查访问的是容器端口 `18080` 还是开发端口 `5173`，再检查服务状态、后端日志和健康接口。 |
| 首次登录失败 | 核对所选角色、启动方式和对应配置文件。已有数据库请通过已有管理员账号处理密码重置。 |
| 生成试卷失败 | 先核对已审核题目是否够用，再检查必选、排除、题型配额和难度是否互相冲突。 |
| 看不到分项建议 | 核对教师权限、收卷与签认状态、模型可用性及数据授权。仍可人工签认。 |
| 学生看不到成绩或解析 | 核对是否已公布、学生是否在名单中，以及成绩和答案各自的开放时间。 |

## 仓库导航

| 入口 | 内容 |
| --- | --- |
| [frontend/src](frontend/src) · [backend](backend) | 路由、工作台、业务组件和 Java 模块 |
| [deploy](deploy) · [scripts](scripts) | 镜像、编排、反向代理、环境初始化和评估工具 |
| [tests](tests) · [frontend/e2e](frontend/e2e) | API 用例、模拟模型、算法实验与浏览器流程 |
| [需求规格 V2.0](docs/01/IntelliExam-v2.0.md) · [技术选型](docs/decisions/001-stack.md) | 产品范围、验收条件、框架选择和取舍 |
| [组卷对照实验](docs/06/r17.md) · [AI 操作及复验](docs/06/r14-r19.md) | 算法数据、助手确认机制、证据校验和独立评分评估 |
| [验收用例](docs/06/cloud-checks.md) · [开发进度](docs/progress.md) · [实施计划](docs/plan.md) | 已验证场景、复现路径和待完成验证 |
