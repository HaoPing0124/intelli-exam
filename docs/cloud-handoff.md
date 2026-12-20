# IntelliExam 智考云 · 云电脑开发交接

> 历史快照。当前启动和测试方法见 [本机环境](07/local.md) 和 [AI 工作流](06/r14-r19.md)。进展以 [进度表](progress.md) 为准。

**交接日期为 2026 年 12 月 18 日（北京时间）。当前分支为 `feature/exam`，本轮业务源码检查点为 `5a8f1bf`。** 后续文档提交会使 HEAD 向前移动。项目处于开发阶段，尚未完成 R01–R22 全量验收，没有发布 v1.0.0。

## 1. 迁移时先做这三件事

1. 把完整交接 ZIP 复制到云电脑，解压到较短的路径，例如 `D:\work`。在编辑器中打开包含 README.md、backend、frontend、docs 的 `intelli-exam` 目录。不要只复制本文、前端 dist 或后端 JAR。
2. 运行下列命令确认版本。只要历史中包含 `5a8f1bf`，就包含本次交接的业务代码。这个版本中学生成绩和错题页面仍待完成。不要切到 main 继续开发，main 目前只保存最初基线，develop 集成到 R04。
3. 按第 4 节准备独立数据库和运行环境。包内没有旧机器的账户、答卷、图片、密码、依赖目录或服务进程。云电脑会从空库开始。学校的通用模板和其他课程文件也不在包内。

```powershell
git status -sb
git log -10 --oneline --decorate
git branch --show-current
git merge-base --is-ancestor 5a8f1bf HEAD
$LASTEXITCODE  # 预期为 0
```

也可从 [GitHub 交接分支](https://github.com/HaoPing0124/intelli-exam/tree/feature/exam) 获取代码。仅在新的空目录下执行以下命令，已解压的工程不用再克隆。

```powershell
git clone --branch feature/exam https://github.com/HaoPing0124/intelli-exam.git intelli-exam
Set-Location intelli-exam
git log -10 --oneline
```

仓库内阅读顺序为 [需求原文](01/IntelliExam-v2.0.md) → [分阶段计划](plan.md) → [持续进度](progress.md) → [本次接口记录](06/handoff-api.md) → [接口契约](04/openapi.json)。散落在聊天中的旧进度估算不作为验收依据。需求原文 SHA-256 为 `FF3B77E8C7301E41585F28DABBDAB035CA90DA19520C20D737D8529EE3E33A72`。

## 2. 目前能用到哪里

|需求|已留下的实现与实测范围|云电脑需继续完成|
|---|---|---|
|R01 / R02|账号、角色菜单、参数与日志，课程、协作教师、教学班、名单、知识点。已有接口和浏览器验证。|回归时注意同一账号登录限流与课程隔离。|
|R03 / R04|题目版本、审核、图片、Excel、Word/PDF 核对，手工拖拽、Choco 硬约束组卷、独立验卷、A/B 及冻结。验过 1001 题分批导出和 42 题 100 分样卷。|保留现有合法解和验卷入口，遗传优化另属 R17。|
|R05 / R06|考前策略、名单去重与通知、个人题序、版本保存、交卷回执、到时收卷、设备代次，前端已有教师与学生页面。|查看第 3 节最新浏览器状态。仍需故障和负载验证。|
|R07|客观判分、简答待签认、人工批改、复核更正与重评、正式公布的服务端和接口用例已具备。|GradingView.vue、GradeEditor.vue 已有在建实现，挂接路由并验证按人、按题批改及重评。|
|R08 / R09|统计、导出、个人结果、错题笔记、掌握与重练接口已测。已有 StatisticsView、StudentTrends、MetricPlot、GradedAnswer 等组件。|教师统计页未挂路由，学生成绩与错题页面缺失。验证答案保密期内所有入口都遵守开放策略。|
|R10 / R11 / R12 / R14|题库、组卷器、统计和建课接口可复用。尚未接通 AI 出题、意图解析、学情报告和页内操作助手。|按基线第 05、13 节开发，所有模型输出进入校验与授权流程。|
|R13|已有 Git 历史、Maven Wrapper、npm 锁文件、CI 配置及部分过程资料。|云端 CI 结果、全量覆盖率、容器、备份恢复、最终十项成果待验证和整理。|
|R15|有 Redis 会话及限流、学生白名单卷面、独立 CPU 组卷池、虚拟线程配置。|缺试卷两级缓存、热点合并、预热、失效与故障对照。不能把现有依赖算作已实现。|
|R16|持久化截止任务、扫描、回执与 Outbox、RabbitMQ 评分及统计消费、重试和运维接口已有代码，重复投递已实测。|延时预览与确认刚接入后端。需补交卷竞态、死信重放、真实停机恢复、多实例测试及运维界面。|
|R17|有库存汇总、规则求解、独立验卷和种子快照。|未落地遗传算法、加权损失和三算法同输入比较。前次分工中的接口草案未经实现。|
|R18 / R19 / R20|已有文档解析、评分表和 Spring AI 依赖。exam-ai 只有模块配置。|需实现文档分段、检索授权、引文校验、辅助阅卷、AI Gateway、用量费用、熔断和失败恢复。无真实模型结果。|
|R21|有接管与切屏控制。监考快照、一次性握手票据、WebSocket、公告勘误、延时及授权收卷接口已编译，学生有通知组件。|监考大屏及路由缺失。须实测握手越权、订阅、补拉、断线、跨节点推送和强制交卷审计。|
|R22|有独立 Actuator 端口、Prometheus 暴露配置和 traceId。|需补业务指标、仪表盘、告警、k6、线程对照、JFR、故障恢复及对账。没有 1000 或 5000 在线达标结论。|

## 3. 交接前核验

本轮使用 Windows 本机隔离服务、合成数据和私有 S3 兼容桶。没有在目标云电脑上运行。

|检查|本次结果|
|---|---|
|Maven verify|通过 41 项，分别为通用协议 3、题目 7、组卷 13、考试 5、评分 6、分析 7。已修复 Proctor.java 监考查询拼接错误。|
|启动与迁移|JAR 启动成功，实际查询 flyway_schema_history 确认 V1 至 V10 均成功。后端和 Vite 代理健康检查成功，导出 97 个 OpenAPI 路径。|
|真实 HTTP 回归|38 项通过，耗时 75.602 秒，含数据库、Redis、RabbitMQ 与附件测试。详见 docs/06/handoff-api.md。openpyxl 有工作簿未设置默认样式的警告。|
|前端|修复 GradingView.vue 的无用赋值后 ESLint 通过。Vitest 5 个文件共 13 项通过，类型检查及生产构建通过。|
|浏览器|Chrome、Edge 各 8 项，共 16 项全部通过，用时约 2 分钟。含教师发布取消、学生离线重连、双标签冲突、窄屏答题卡、设备接管及超时收卷。尚未覆盖阅卷和复习页面。|
|专项记录|此前独立重投同一份客观卷的两个业务事件各两次，最终 1 份回执、3 条题目评分、1 条成绩历史、总分 6.00。此结果只覆盖该用例。|

以下是近期真实提交，均在 feature/exam 历史中。

|提交|内容|
|---|---|
|6dd9701|develop 的 R04 集成点|
|73c7a14、137f11a|考试策略和名单、个人作答、超时和交卷|
|e6e1bf3、fe4d2ef|V8 阅卷判分和 V9 统计复习|
|3b6bb09、05101e9|RabbitMQ 投递、V10 监考服务、OpenAPI 契约|
|5d3ac75、5a8f1bf|考试页面、通知、阅卷及统计的在建前端|

## 4. 在新 Windows 云电脑启动

建议使用 PowerShell 7。项目是 Java 21 的 Spring Boot 4.2.1 多模块单体，前端 Vue 3 + TypeScript + Vite。Node 版本锁在 frontend/.nvmrc（24.24.0），Maven Wrapper 会下载 3.9.16。准备 Git、JDK 21、Node 24.24、Python 3.12 以上和 Chrome / Edge。首次安装需要能访问 Maven Central 与 npm。无需复制原电脑 .local 目录。

### 4.1 先准备中间件

|服务|本机曾用端口|云电脑默认端口和要求|
|---|---|---|
|MySQL 8.4|13385|3306。建立空库 intelliexam，字符集 utf8mb4。为项目专用账号授予该库建表、索引、外键、建视图及读写权限。|
|Redis|16385|6379。供登录、撤销、限流与监考票据使用。身份校验失败时系统会拒绝请求。|
|RabbitMQ 4.4|15685|5672。使用专用账号，需在目标 vhost 具备配置、读、写权限。|
|S3 兼容存储|18335|自行设置 S3_ENDPOINT 和私有桶。原机使用 SeaweedFS。缺配置时附件不能使用，相关测试会跳过。|
|Java / Vite / 管理端|18085 / 15173 / 19085|8080 / 5173 / 9091。请在云电脑桌面内通过回环地址访问，勿直接开放数据库、消息或管理端口。|

已有数据库切勿清空。原机数据为测试数据，交接包默认按新库运行。如要保留原库，另行安全迁移数据库、私有对象桶及必要配置后再核对引用。Flyway 自动按 V1–V10 执行，已应用的迁移不回改，新增从 V11 起。项目专用 Compose 尚未完成，当前不能直接使用设计文档的最终一键部署命令。

### 4.2 配置第一窗口并启动后端

在工程根目录执行。若已存在 .env，保留它并检查内容。

```powershell
if (!(Test-Path -LiteralPath .env)) { Copy-Item .env.example .env }
notepad.exe .env
```

编辑 .env，每行一个 `名称=值`，不要添加引号或行尾注释。最少设置以下内容。

- DB_NAME、DB_USER、DB_PASSWORD 与新库一致，非默认地址加 DB_HOST、DB_PORT。Redis 用 REDIS_HOST、REDIS_PORT、REDIS_PASSWORD，RabbitMQ 用 MQ_HOST、MQ_PORT、MQ_USER、MQ_PASSWORD。
- JWT_SECRET 必须为至少 32 个随机字节的 Base64。PowerShell 7 可执行 `[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))`，输出仅存私有 .env。首次空库启动设置 BOOTSTRAP_PASSWORD，取 10 至 72 字节强口令。默认管理员账号为 admin。已有账号的库不会因改该变量而重置密码。
- 本地开发将 ALLOWED_ORIGINS 改成 `http://127.0.0.1:5173,http://localhost:5173`，OPENAPI_ENABLED 改成 `true` 以导出契约。需要图片时补齐 S3_ENDPOINT、S3_BUCKET、S3_ACCESS_KEY 和 S3_SECRET_KEY。AI 变量可暂时留空。
- .env 保存在云电脑私有工作区内，禁止提交、发到聊天里或放进迁移包。Spring 启动不会自动载入此文件。以下命令将值导入当前终端进程。

```powershell
Get-Content -LiteralPath .env -Encoding utf8 | ForEach-Object {
    if ($_ -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
java -version
Set-Location backend
.\mvnw.cmd -B -ntp verify
if ($LASTEXITCODE -ne 0) { throw '后端构建失败，先看第一条 ERROR' }
java -jar .\exam-boot\target\intelli-exam.jar
```

### 4.3 第二窗口启动前端

另开终端，从仓库根目录执行。后端非 8080 时先设置 `$env:BACKEND_URL` 为实际后端地址，不附加 /api。

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/v1/health
Set-Location frontend
node --version
npm.cmd ci
npm.cmd run dev
```

浏览器打开 [本地登录页](http://127.0.0.1:5173)，用 admin 和刚才设置的口令登录。新库默认不创建演示师生或课程。管理员建号后，以教师身份创建课程、班级、题库和试卷。

### 4.4 第三窗口重新验证

从仓库根目录执行。先在本窗口重复 4.2 的 Get-Content 环境变量导入段，确保 BOOTSTRAP_PASSWORD 是测试管理员当前口令。测试会创建合成账号与考试，仅在独立测试库执行。

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r tests/requirements.txt
$env:IE_TEST_URL='http://127.0.0.1:8080'
$env:IE_UI_URL='http://127.0.0.1:5173'
.\.venv\Scripts\python.exe scripts/contract.py --base $env:IE_TEST_URL --proxy $env:IE_UI_URL
.\.venv\Scripts\python.exe -m unittest discover -s tests/api -v
Set-Location frontend
npm.cmd run lint
npm.cmd test
npm.cmd run build
npm.cmd run e2e
```

Playwright 本机模式查找系统 Chrome 和 Edge。未安装这两个浏览器时，可按 CI 配置使用 `$env:CI='true'` 和 `npx.cmd playwright install chromium`，这只验证 Chromium。tests/api/verify_delivery.py 带原机端口与 MySQL 测试配置保护，不在普通 unittest 中执行，不要直接指向生产环境。

## 5. 下一次开发建议从这里接手

1. 先保持 feature/exam，核对 Git 状态和迁移版本。确认独立环境现有测试通过，再用新分支或小提交推进。不要覆盖用户改动，不要并发对同一 backend/target 执行多次 Maven 构建。按真实测试结果更新 docs/progress.md。
2. 优先补齐 R07–R09 页面闭环。在 frontend/src/router/index.ts 注册 /teach/grading、/teach/results，权限分别为 grading.manage 和 score.analyze。复用 views/teacher/GradingView.vue、StatisticsView.vue 及 api/grading.ts、analysis.ts。新建 /study/results 和 /study/review，使用 score.read 和 wrong.review。页面权限由菜单和前端路由共同决定，后端继续检查身份和归属。补充从交卷到签认、公布、复习的双浏览器脚本。
3. 接通 /teach/exams/:id/monitor 和 /admin/operations。先给 MonitorController、Proctor、LiveChannel 和 DeliveryAdmin 写真实接口及 WebSocket 测试，覆盖越权、加时预览变化、受限人数、过期写入和重复交卷。不要让学生页面通过公告或报告反推出答案。
4. 完成 R15、R16、R21、R22 可靠性及验收。保留 lock 顺序为考试策略 → 资格 → 作答，取锁后用数据库 UTC 判断时间。Outbox 事件与回执同事务，消费者先提交再 ACK。缓存只存白名单卷面。压测要使用隔离合成数据，记录真实延迟、失败及最终分数对账。
5. 在 exam-paper 现有 Blueprint、Assembly、Examiner 上推进 R17。然后按原文推进 R18–R20、R10–R12、R14。使用成熟开源依赖，记录版本与许可证。仅在用户确认后使用收费服务或敏感凭据。按任务难度分配子模型，分别约定文件归属，集中执行集成测试。
6. 最后处理 CI、Compose、Nginx、备份恢复和十项归档。学校模板待用户后续提供，保留 01 需求、02 设计、03 数据库、04 接口、05 源码 Git、06 测试、07 部署、08 用户手册、09 答辩 PPT、10 总结报告的编号。已有资料集中在 docs/01、04、06、assets、decisions。未通过的门槛不能标成已验收。

### 代码定位

- backend/exam-boot/src/main/resources/db/migration 存放 Flyway 迁移。backend/exam-boot/src/main/java/cn/intelliexam/delivery 负责 RabbitMQ 和人工重放。
- backend/exam-examination 管时间、答题、超时、监考。考试接口从 AttemptController 和 ExamController 入手。答案冲突看 AnswerBook，幂等交卷看 Submission，后台兜底看 DeadlineWorker。
- backend/exam-grading 管评分和开放策略，特别留意 Disclosure 的跨场次保密。backend/exam-analysis 管统计、错题及重练。对照 tests/api/test_grading.py、test_analysis.py 和 test_attempts.py 复现。
- frontend/src/views/student/AttemptView.vue、api/attemptSession.ts 管作答与本地暂存。frontend/e2e/exam.spec.ts 是现成的真实师生数据准备与浏览器交互范例。
- 浏览器证据见 [教师排考](assets/exam-compose.png)、[学生作答](assets/attempt.png)、[窄屏答题卡](assets/attempt-mobile.png)。

## 6. 给云电脑上新会话的起始提示词

> 请在当前 intelli-exam 仓库接续开发，先读 docs/cloud-handoff.md、docs/progress.md 和完整的 docs/01/IntelliExam-v2.0.md。V2.0 是唯一需求与验收基线。当前应在 feature/exam 或其后续分支，历史包含 5a8f1bf。先检查本机环境、Git 状态和数据库迁移，重跑现有测试，再完成 R07–R09 的教师和学生页面、真实端到端联调，再按交接清单推进其余 R01–R22。请按难度分配子模型，复用适合的开源依赖。使用中文注释和说明，每个独立功能实测、自审、提交并更新 docs/progress.md。允许非强制推送到 HaoPing0124/intelli-exam。禁止虚构数据、使用模拟接口代替真实功能或提前宣布验收。涉及付费、敏感凭据、不可逆操作和重大业务变更时向我确认。学校交付物模板随后提供。
