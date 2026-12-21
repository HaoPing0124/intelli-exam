# 进度与交接

接手先运行 git status -sb、git log --oneline --decorate -15，核对本表和实际迁移。阶段编号见 [计划](plan.md)。负责人统一为 Codex，评审均为单人自审。证据只覆盖写明的场景。

## 需求差距表

|编号|范围|阶段|状态|提交或分支|验证与遗留|
|---|---|---|---|---|---|
|R01|身份、角色菜单、参数、审计|02|已验证|fc36af1、feature/identity|9 项接口与 4 项浏览器场景，见 02b|
|R02|课程、协作教师、班级、名单、知识点|02|已验证|feature/course|5 项接口及双浏览器课程链路，见 02c|
|R03|题目版本、附件与导入审核|03|已验证|06d5aa5、feature/question|7 组接口、双浏览器及千题跨批核对，见 03a、03b|
|R04|手工和约束组卷、冻结|04|已验证|ac7b9b0、98365aa、feature/paper|13 项组卷测试、3 组接口、双浏览器，见 04a–c|
|R05|发布、候选资格与考试策略|05|已验证|73c7a14、5d3ac75|考试策略、名单与教师页面，见云电脑交接|
|R06|入场、保存、恢复、交卷|05|已验证|137f11a、5d3ac75|作答、冲突、接管与回执双浏览器通过，负载另验|
|R07|判分、人工复核与更正|06|部分实现|df9f643|阅卷页已接入，真实接口 3 项通过|
|R08|成绩策略、统计与导出|06–07|部分实现|df9f643|已接通统计与公布页，待双浏览器|
|R09|错题、笔记和练习|07|部分实现|df9f643|成绩与错题页已接通，分析接口 4 项通过|
|R10|AI 草稿与解析|08|已实现|b521029|4 类题型校验、防注入隔离、引文核验、草稿编辑与审核入库。此前 DeepSeek 已验证单选题样本|
|R11|自然语言蓝图|08|已实现|ca6e593|库存聚合、蓝图解析、权限过滤与 PaperRules。此前 DeepSeek 已验证组卷蓝图|
|R12|基于指标的学情报告|08|已实现|03e8f0f|师生分权、后端指标渲染、缓存隔离、低样本提示。此前 DeepSeek 已验证学生报告与缓存命中|
|R13|工程、质量与交付|01、09、10|部分实现|feature/exam|构建、契约和隔离回归见下方最新实测。生产环境部署和大规模压测待验证|
|R14|页内操作助手|08|已实现并联调|50efd14、ddc434c|V14 会话与动作、白名单执行、消歧、确认、幂等、断线恢复和离线预填。见 [使用与复验](06/r14-r19.md)|
|R15|请求隔离、两级缓存|072|部分实现|49b2afb、833036c|两级缓存实测，待故障和负载对照|
|R16|截止任务、延时、可靠投递|071|部分实现|feature/exam|加时、强收和主动提交竞态已测，待停机恢复|
|R17|库存和遗传优化|073|部分实现|c57f92d|三算法 300 次实验，质量快照权限接口通过，待自然语言联调|
|R18|课件检索与证据|08|已实现，向量供应商待验证|b521029|V12 版本化切块、撤权阻断和词法兜底。本轮 MySQL、私有对象存储、检索及撤权回归通过，DeepSeek 联调未使用向量端点|
|R19|采分点辅助阅卷|08|已实现并联调，独立盲评待样本|c116544|V15 逐项证据、脱敏、扣分去重、复核排序、教师签认对照和分组评估工具。见 [使用与复验](06/r14-r19.md)|
|R20|AI 网关与费用|08|已实现并联调|a92bb70、9b0b7c4|复用四维配额、调用审计、无密钥降级。DeepSeek 和本机模型均经 R20。管理页按真实记录展示费用、预留和失败|
|R21|实时监考与接管|071|部分实现|feature/exam|监考和接管实测，切屏例外见 decisions/002-switch-policy.md|
|R22|指标、部署、压测|072、09|部分实现|318b4cb|监控配置已预检，负载待实测。备份恢复预留、暂缓|

## 2026-12-18 开工

- 逐行阅读 V2.0 全文 499 行，复制原件至 docs/01，SHA-256 为 FF3B77E8C7301E41585F28DABBDAB035CA90DA19520C20D737D8529EE3E33A72。工作区仅有通用文档模板，未发现项目代码、迁移、测试或 Git 历史。新建子目录独立仓库。
- Windows，系统 JDK 25.0.1、Node 24.11.1、npm 11.6.2、Git 2.51.2，可用 Maven 3.9.16 缓存。已有 MySQL 8.0.39 实例不接入。无 Docker 命令，WSL 2 报 HCS_E_SERVICE_NOT_AVAILABLE。Ollama 本地模型列表为空。暂不涉及外部付费调用和远程推送。
- 初始检查命令为 Get-ChildItem、git status、Get-FileHash、java -version、node --version、mysql --version、wsl --list --verbose、ollama list。未运行任何业务测试。
- 下一步按 01 准备独立 JDK 21 和 MySQL 8.4，构建前后端并验证。

## 01 工程基座

feature/foundation 已在本机完成编译、迁移、统一响应、OpenAPI、前端代理和独立指标端口。运行命令、问题与结果见 [阶段 01](06/01-foundation.md)。基线提交 415b249。CI 已编写，未远程执行。下一步 R01。

## 02a 身份与会话

工程基座 be35dba 已合入 develop。feature/identity 执行 mvnw.cmd verify、npm run lint、npm test、npm run build 全部通过。python tests/api/test_sessions.py -v 共 3 项通过。并发复用同一刷新令牌仅成功一次，注销后刷新和访问均为 401。npm run e2e -- login 在本机 Chrome 和 Edge 各通过 1 项，见 [桌面](assets/login.png) 和 [窄屏](assets/login-mobile.png)。

自审核对了凭据散列、数据库撤销版本、Redis 会话期限与刷新锁。切换 Git 分支时 Vite 热重启读取了临时配置，初次浏览器请求被拒且预打包缓存过时，显式绑定 127.0.0.1 并使用 --force 后复测通过。下一步是系统管理与教学范围。

## 02b 账号与授权

- 身份提交 fc36af1。feature/identity 新增管理台、角色菜单、自定义授权、批量建号、停用和重置、两种审计、参数和通知中心。账号每次按当前角色及关联授权查询，不能跨角色类别分配菜单。内置角色只读，自定义角色可改。企业密码策略可另行增强。
- 本机隔离 MySQL 8.4.11 执行 V2，Redis 会话、RabbitMQ 服务已恢复。mvnw.cmd verify、npm run lint、npm test、npm run build 成功。python -m unittest discover -s tests/api -v 通过 9 项，含撤销、重置、禁用、批次重复、授权拒绝和配置冲突。npm run e2e -- admin login 在 Chrome 和 Edge 共通过 4 项，核对账号表 16 行含初始管理员，USER_CREATE 日志 15 行。见 [管理总览](assets/admin.png)。
- 自审发现 Vue 模板内多语句被格式化工具折行造成编译失败，修正为函数后复测。仍需综合回归与独立部署。下一步 R02。

## 02c 教学范围

R01 管理端提交 dffde3f。feature/course 使用 V3 迁移和 CourseAccess 校验课程归属。课程与班级通过 course_class 关联，只有来源课程的教师能编辑原班名单，开放前无法凭码加入。修改名单不追溯更改考试快照。

- 本机 mvnw.cmd verify、前端 lint、构建及 Vitest 4 项通过。python tests/api/test_courses.py -v 通过 5 项，含并发同名、协作撤权、轮换、批处理回滚和知识点环。npm run e2e -- course 在两种浏览器均跑通建两班、开放、加入和刷新大纲，见 [学生课程](assets/course.png)。
- 自审修复可选移除标志反序列化失败、搜索与建课输入同名。核心授课边界由服务端校验。下一步 R03 附件、版本和导入审核。

## 03a 版本与私有附件

教学提交 26cf756。feature/question 新增 V4，按题目版本固化选项、知识点路径、采分点和附件。mvnw.cmd verify 共 10 项通过。python tests/api/test_questions.py -v 本机 4 组全部通过，包括真实 S3 读写、会话间票据隔离、审核与历史版本、恶意富文本过滤。

存储使用 [SeaweedFS 4.58](https://github.com/seaweedfs/seaweedfs/releases/tag/4.58)，[Apache-2.0](https://github.com/seaweedfs/seaweedfs/blob/master/LICENSE)。首次运行参数被 PowerShell 拆分后已停止，改为逐参数引号，禁用 WebDAV，核对 12 个监听端口全部为回环地址，匿名 GET 私有桶为 403。未启用该对象库的向量服务。下一步导入与编辑器联调。

## 03b 导入、审核与题库页面

题库核心提交 06d5aa5。feature/question 完成 Excel 模板、逐行核对、文档提取、确认及分批导出，并使用 Tiptap 编辑，DOMPurify 与 Jsoup 分层过滤。扫描 PDF 提示 OCR，不伪造提取。旧版见[题目详情](assets/question.png)。

- 本机 mvnw.cmd verify 10 项、前端 lint、Vitest 4 项及构建通过。python tests/api/test_import.py -v 的 3 组验证通过，覆盖 Word/PDF、批次幂等、公式防护、行号修正与失败回滚。openpyxl 读取 POI 文件提示无默认命名样式，实际字段读写与单元格类型断言均通过。npm run e2e -- question 在 Chrome 与 Edge 各通过 1 项。更新契约共 46 个路径。
- 自审发现首批 1,000 题之后会被截断，改为分批范围、单批快照与数量校验。python tests/api/bulk_export.py 真实导入 1,001 道合成判断题后导出两份 XLSX，逐条比对全部原序号相等。连续成功提示叠加遮住详情已修复。下一步 R04。

## 04a 约束组卷与独立验卷

题库提交 64e944e 已合入 develop。feature/paper 直接依赖 [Choco Solver](https://github.com/chocoteam/choco-solver) 6.0.4（BSD-3-Clause）。代理 TLS 失败，Maven 直连中央仓库成功，JAR 与仓库校验值一致。按题型、难度、相关知识点与历史重复分组。等价组下界为必选数，配额变量之和不超过取题数，减少大库搜索变量。验卷绕开求解器，从最终题目重算各项。按分值的比例精确到 0.01 分，不能满足时不放宽。

- mvnw.cmd -pl exam-paper -am verify 通过 23 项，含 13 项组卷测试。样卷 42 题 100 分、13/21/8、知识点至少 20 分、缺两道困难单选、同种子乱序复现、多标签冲突、过期预算与篡改均已检查。新增边界测试后本阶段 exam-paper 中 Assembly、Blueprint、Examiner 共覆盖 239/248 分支，225/225 行。只覆盖当前算法，不代表后端整体覆盖。
- 自审核对必选不重复、旧版本冲突、按分值取整及预算退出。下一步接入持久化、冻结、界面和 API 级验证。

## 04b 试卷存储与 API

组卷算法 ac7b9b0。本机应用 V5。试卷版本下保存分区、顺序和分值，自动卷记录候选版本、曝光、相关标签、规则、种子、耗时和验卷报告。A/B 卷同事务保存。CPU 执行器限 1–4 个工作线程与 8 个排队任务。每个组卷任务预算 4 秒，搜索时不占用数据库事务。发布按课程、试卷次序加锁，发布成功再更新曝光。新修订保存新稿。

- 本机 mvnw.cmd verify 23 项通过，python tests/api/test_papers.py -v 3 组通过。测试客户端首次发送中文未编码失败，改为统一 URL 转义后复测。覆盖跨课程、学生及运维越权、未审核题、重复版本、同时发布只成功一次且曝光加一、原题改动归档后读旧版、84 题库存 A/B 卷、重现与缺口。MySQL 核对两份报告候选数 84，当前样本重复率 0.0，不推断其他库存也零重复。契约 51 路径。
- 自审区分同纸修订与新试卷复制，历史冻结版仍可供考试选择。下一步实现教师组卷页。

## 04c 教师组卷

持久化提交 98365aa。手工编辑器复用 SortableJS，支持鼠标拖拽、键盘上下移动、分区移动、修改题分、复制与历史版本。规则表单包含两种比例、按题型设置难度下限、知识点、必选、指定题库、排除和同条件双卷，见[规则页](assets/rules.png)。默认值使用基线样卷，库存数来自实际查询。

- 前端 lint、构建通过。自审发现新增用例文件名不匹配 Vitest，统一为 spec.ts 后实跑 6 项通过。npm run e2e -- paper 在 Chrome 与 Edge 各通过 1 项，包括拖拽和键盘顺序保存，冻结 7 分、修订 10 分、重载 7 分、复制并新增分区得 9 分、缺题提示、调整规则后成功生成。遗传优化与算法比较留在 073。下一步 R05、R06。

## 05a 考试策略和名单

组卷 UI 提交 14c8412。feature/exam 执行 V6，草稿只能选择已冻结卷和已开放班级，支持乐观锁、发布、名单去重、跨班快照、开考前单人资格撤销与恢复、取消和通知。按课程时区展示的时间由 UTC 存储，显示状态和入场判断由服务端计算。成绩时间是教师正式发布后的最早开放限制，答案未设时间默认不公开。

- mvnw.cmd verify 26 项通过，其中 ExamClock 单独覆盖 18/18 分支和 14/14 行。python tests/api/test_exam.py -v 3 组通过。并发发布草稿成功一次，重叠班级同一考生留一条资格，发布后改名册未影响考试，取消后通知可见。契约 57 路径。
- 自审核查课程归属、资格版本和学生返回字段。下一步接入个人作答和界面。

## 05b 个人作答、交卷与截止扫描

考试策略提交 73c7a14。已按授权推送并核对 GitHub 三个分支，未改写任何历史。新增 V7，资格和个人题序只创建一次，卷面白名单查询，学生选项用个人卷上持久化的顺序编码。声明式事务内锁定场次、资格、作答，截止时间取锁后数据库时刻，过期只结算已保存数据。版本冲突返回自己的最新值。断线后可重进，跨会话接管需再次验密并递增代次。

- mvnw.cmd verify 28 项通过。python tests/api/test_attempts.py -v 4 组通过，覆盖 6 并发进入、8 并发交卷、最终变更整批回滚、幂等、脱敏、超时、缺考、显式重考、切屏合并及新设备接管。MySQL 抽查 6 份回执编号全部唯一，均有关联待发送事件。此时尚未接通 MQ 消费，不能据此判定阅卷完成。
- V8、V9 随本机联调库一起验证迁移，分别归档到后续评分与统计提交。自审核对 CORS 请求头及回执产生顺序。契约 63 路径。

## 2026-12-18 云电脑交接

接续入口见 [云电脑交接文档](cloud-handoff.md)。业务代码至 5a8f1bf，分支 feature/exam。后续文档提交保留本次状态，未合入稳定分支。原机 .local 配置、运行时服务数据和账号不随包迁移。

- 06 / 07 后端提交 e6e1bf3、fe4d2ef。客观判分、人工签认、勘误重评、正式公布、统计与复习纳入本机真实回归。阅卷、统计界面保留在建版本，学生查分和复习入口待做。
- 071 投递提交 3b6bb09。改用 spring-boot-starter-rabbitmq 后消费成功。隔离库使用 verify_delivery.py 重投两类消息，核对一份回执、三条题分与一份总分 6.00。05101e9 保存监考后端，修复 Proctor 查询拼接，待完整监考验收。
- 5d3ac75 接入考试界面。修复阅卷页 ESLint 后，前端 lint、生产构建、13 项 Vitest 通过。Chrome 与 Edge 真实 Playwright 各 8 项均通过，含刷新重连、双标签冲突、接管与超时。Maven verify 41 项通过，V1–V10 迁移历史均成功，OpenAPI 97 路径。[真实 API 回归记录](06/handoff-api.md) 共 38 项通过。尚未在目标云电脑复现。下一步先接通阅卷、成绩、复习和监考页面。

## 2026-12-18 云端接续 · feature/exam

- 实际克隆并 fetch 核对为 25dde26，含 5a8f1bf。原文 SHA-256 一致，迁移 V1–V10 未回改。原交接记录中的“已验证”指原机，云端按此后记录单独计。
- 云端原始基线 Maven verify 41 项通过，前端 ESLint、vue-tsc、Vitest 13 项及生产构建通过。首次 npm ci 使用系统 Node 24.22.3 产生引擎警告，后续检查切换至项目 24.24.0。初始 Java 仅有运行环境，改用校验通过的 Corretto JDK。
- R13 接入 [独立环境脚本与部署入口](07/local.md)。Docker Compose config 校验通过，未证明全栈镜像构建与备份恢复。验收组见 [T01–T14](06/cloud-checks.md)。[切屏策略例外](decisions/002-switch-policy.md) 已获用户确认。

### R15 卷面缓存开发

新增 StudentSheet 白名单和 PaperCache、PaperRedis、PaperWarmup、PaperInvalidation。主仓 Maven 中 3 项 StudentSheetTest 与 7 项 PaperCacheTest 通过，详见 [R15](06/r15.md)。默认 OFF 保持既有读库方式。真实 Redis 命中、跨实例回填、故障和线程压测另验，不能据单测推断吞吐量。

### R17 质量优化与复现实验

- 基于 Blueprint、Assembly、Examiner 扩展 Optimizer、Quality、Inventory 和原组卷表单，保留原 API 默认行为，算法及报告写入原快照，无新迁移。前端类型检查和生产构建通过，Maven 组卷模块 22 项通过，1 个按开关运行的对比实验在常规测试中跳过。
- 独立执行三算法同输入实验，300 次含故意不可行和超时场景。运行 python3 tests/performance/r17/check.py 核对全部 145 份合法卷。40 对常规规则与遗传样本中遗传总损失更低，耗时等单项有代价。见 [R17 报告和 CSV](06/r17.md)。尚需真实业务接口与 R11 集成核验。

### R15 启动回归及修复

主仓 verify 通过后，真实启动发现 Boot 4.2.1 同时提供 redisMessageListenerContainer，PaperInvalidation 的构造器按类型无法唯一注入。使用 @Qualifier("paperListener") 选择项目订阅容器，重新打包、启用 TWO_LEVEL，服务启动成功。MySQL 8.4.11 空库应用 V1–V10，Redis、RabbitMQ 健康，未修改历史迁移。

### R07–R09 判分与复习联调

在 feature/exam 接通教师阅卷和成绩分析，增加学生成绩、错题筛选、重练、自评与冲突恢复。相关页面位于 frontend/src/views/teacher 和 student。/scores 增加可选 examId，继续限定当前学生及公布时机，深链只定位获授权的考试。运行中的 JAR 导出 97 条 OpenAPI 路径，参数变化限于 /scores、Generate 的可选优化配置与两个引用类型。

- 前端 ESLint、vue-tsc、生产构建、7 个文件共 20 项 Vitest 通过。首次重练重试断言错误读取 radio.disabled，改为浏览器的 :disabled 语义以包含 fieldset 的禁用状态，重试复用原请求体。懒加载图表块 524.58 kB 有构建体积警告。
- test_grading.py 的 3 项及 test_analysis.py 的 4 项真实回归通过，覆盖签认限制、重评、公布、失分题、保密期和成绩手算。浏览器验证另记。当前无 AI 辅助阅卷验收结论。

### 2026-12-19 云端监考与回归

- feature/exam 基于 df9f643。Proctor、MonitorView、OperationsView 与 tests/api/test_proctor.py 已集成。V1–V10，44 项 API 全过，含 5 项监考、授权、WebSocket 及加时和交卷竞态。97 路径契约通过。系统 Chromium 复测了断网、双标签、换机、到时收卷及监考。原换机测试在第二次登录前已到期，测试时间改为 65 秒，业务计时未改。
- 只读核对 28 份回执、9 份成绩和 19 份待人工评分，无回执或分数差异。两份活跃试卷缓存通过字段白名单检查。
- 按用户最新要求暂停交付文档，备份恢复仅预留。暂停前做过一次隔离新库、新桶核对，9 表和 1 个附件摘要相符，未做生产恢复。GitHub 本会话认证返回 401，尚未推送。

### 2026-12-19 暂停与移交

- 最后业务版本 e1b64e1，监控与检查工具 8539c65。系统 Chromium 10/10 复测通过，包含完整阅卷公布和学生复习。新开发范围以 [给下一位 AI 的说明](next-ai-handoff.md) 为准。
- 用户要求暂停 R14 安全执行和 R19 辅助阅卷，草稿未并入本分支。人工评分照常保留。交接源码 V1–V10，实验库曾迁移至 V13，后续用新隔离库。交付文档和备份恢复暂缓。
### 2026-12-19 接续开发（R20 / R11 / R18 / R10 / R12 / R13）

- 基于 `b853642` 在 `feature/exam` 分支连续完成以下提交，严格保留既有 Git 历史与 `V1–V10` 迁移：
  - `a92bb70`：R20 统一模型网关（`V11__ai_gateway.sql`）、配额预占结算、调用审计、脱敏错误映射与管理端 `/admin/ai` 用量页。
  - `ca6e593`：R11 自然语言组卷蓝图解析（`NlPaperService`）、课程知识点白名单过滤、歧义/假设/库存预警与 `PaperRules.vue` 表单接入。
  - `b521029`：R18 课件版本化切片检索与 R10 AI 溯源出题草稿审核入库（`V12__ai_materials_and_generation.sql`），含防复活、撤权即阻断、精确引文核验、防提示词注入边界及教师端 `/teach/ai` 页面。
  - `03e8f0f`：R12 师生 AI 学情分析报告（`V13__ai_reports.sql`），含 `MetricRenderer` 后端指标注入、8 维缓存隔离、样本不足标注，以及教师 `StatisticsView.vue` 集成与学生 `/study/report` 页面。
  - `3bda9d3`：R13 前端工程优化，在 `vite.config.ts` 中拆分 `echarts` 与 `zrender` 分块，消除 `MetricPlot` 524.58 kB 告警（降至 1.69 kB），并补充 `frontend/src/api/ai.spec.ts` 契约测试。
- **真实运行与测试记录**：
  - 后端：`./mvnw -B -ntp verify` 全 12 模块构建与打包通过，测试 **83 项通过**（其中 `exam-ai` 23 项），1 项跳过（`ComparisonTest` 基准开关），0 失败。
  - 覆盖率：`sh scripts/coverage.sh` 实测全后端行覆盖 **32.47% (1561/4808)**（较基线 25.44% 提升）；核心算法分支覆盖 `[Assembly, Blueprint, Examiner, Optimizer, Quality]` **93.60% (483/516)**、`[ExamClock]` **100.00% (18/18)**、`[Marking]` **100.00% (34/34)**。
  - 数据库迁移：在本地 MariaDB 10.11.19 隔离空库真实顺序执行 `V1`–`V13` 共 13 份 Flyway SQL，全部无报错通过；下一可用迁移号为 **`V14`**。
  - 前端：`npm run lint`、`npm run typecheck`、`npm test`（8 个文件 24 项 Vitest 全通过）、`npm run build`（0 警告）全部通过。
- **未验证项与环境限制（如实说明）**：
  - 真实大模型/向量化在线 API 联调：用户计划后续提供真实 API Key，当前仅验证零密钥启动降级与本地 Mock/单测链路。
  - R15/R16/R22 容器全栈部署、多实例故障演练与 k6 大规模压测（1 万账号 / 5 万题 / 1000 在线）：当前沙箱无 Docker、无 root 权限且仅 2 vCPU / 7.8 GiB 内存，未执行容器全栈压测与故障切换实测。
- **当时交接时预留的模块，后续已在本分支完成**
  - **R14（页内操作助手与安全执行链路）**：未实现 `AssistantDrawer` 与写库工具链，完整保留 `ModelGateway.Data.INSTRUCTION`、`V2` 中 `assistant.write` 权限位及既有课程接口。
  - **R19（采分点辅助阅卷证据校验与教师签认）** 当时仅保留 `ModelGateway.Data.ANONYMOUS_ANSWER`、R07 人工签认与 R03 采分点契约。签认始终由教师本人执行。
- **真实 DeepSeek 在线联调验证（无密钥入库）**：通过环境变量 `IE_LIVE_AI_KEY`（未写入任何文件）针对 `https://api.deepseek.com` / `deepseek-chat` 执行 `LiveDeepSeekSmokeTest`，**3/3 项全部通过**（耗时 8.989s）：
  - R20/R11：`SpringModelGateway` 真实调用返回合法 JSON 组卷蓝图，正确解析并结算 `Tokens[input=108, output=69]`；
  - R10：真实生成单选题并通过 `QuestionDraftValidator` 逐字原句引文校验（`Tokens[input=239, output=212]`）；
  - R12：真实生成学情报告并通过 `MetricRenderer` 后端权威数值替换，零编造指标 ID（`Tokens[input=218, output=472]`）。
  - 另附零密钥运行时配置模板 `deploy/ai-provider.example.yml`。注：DeepSeek 官方暂不提供 Embedding 端点，R18 在未配置独立向量供应商时自动降级词法检索（可按需追加独立 Embedding 供应商）。

### 2026-12-19 质量加固、本机全栈 API 回归与 OpenAPI 契约同步

- **后端单测补齐与编译清理（`21e247b`）**：
  - 消除 `EventRelay.java` 弃用方法编译告警（`isAck()` -> `ack()`），全 12 模块 0 编译告警。
  - 为原 0 单测 / 低覆盖模块补齐 5 组单元测试（`CommonCoreTest`、`SecurityCoreTest`、`DocumentReaderTest`、`ReviewScheduleTest`、`AiErrorsAndCircuitTest`），后端单测增至 **92 项通过**（4 项环境开关跳过，0 失败），单测行覆盖率由 32.47% 提升至 **34.40% (1654/4808)**。
- **本机隔离 MariaDB 10.11 + Redis + `intelli-exam.jar` 真实全栈 API 回归与缺陷修复**：
  - 新增零密钥确定性接口集成测试 `tests/api/test_ai.py`，覆盖 R20（`/ai/admin/overview`、`/calls` 权限隔离）、R18（课件列表、检索结构、撤权权限与无 S3 时 503 降级）、R11/R10/R12（状态查询、跨角色 403 拦截、无课件证据 422 拒答及无密钥 503 优雅降级）。
  - 实测中暴露并修复 `LearningReportService.studentReport` 的两处真实 SQL 字段/表名缺陷（`e.answer_visible_at` -> `e.answers_at`、`classroom` -> `course_class`）。
  - 本机实测通过 `test_ai`、`test_identity`、`test_sessions`、`test_questions`、`test_import` 共 **18 项通过 / 1 项跳过（S3）/ 0 失败**（注：既有 `PaperWriter`/`CourseController` 使用 MySQL 8.0 专属 `FOR SHARE` 语法，在 MariaDB 10.11 下不兼容，已按不改动既有核心业务 SQL 原则保留，部署 MySQL 8.0 后可运行完整 12 套 API 回归）。
  - 挂载 JaCoCo 代理合并单测与本机 API 回归执行数据，`sh scripts/coverage.sh` 实测全后端行覆盖达到 **57.84% (2781/4808)**；核心算法分支覆盖维持 `[Assembly, Blueprint, Examiner, Optimizer, Quality]` **93.60%**、`[ExamClock]` **100.00%**、`[Marking]` **100.00%**。
- **OpenAPI 契约同步与前端路由权限单测**：
  - 从本机运行实例 `/v3/api-docs` 实时导出并同步 `docs/04/openapi.json`，接口路径由 **97 条更新至 113 条**（完整收录 16 条新增 `/api/v1/ai/**` 契约，保留全部 97 条既有契约）。
  - 新增 `frontend/src/router/index.spec.ts` 验证 `/admin/ai`、`/teach/ai`、`/study/report` 路由注册、首页回退及跨角色权限拦截；前端 `eslint`、`vue-tsc`、`vitest`（**9 个文件 27 项全通过**）与 `vite build`（0 告警）全部通过。

### 2026-12-19 AI 服务层单测、前端组件测试、DeepSeek 全栈 HTTP 闭环与 CI 对齐

- **AI 核心服务层单元测试**：
  - 新增 `GatewayLedgerTest`（四级配额预占、限流/预算/并发上限拒绝、待核销保留与结算冲正）、`MaterialServiceTest`（词法降级检索、撤权阻断与切片鉴权读取）与 `QuestionGenerationServiceTest`（草稿审核入库、证据绑定与防重复处理）。
  - `./mvnw -B -ntp verify` 全 12 模块 0 告警通过，后端单测增至 **100 项通过**（4 项环境门控跳过，0 失败），纯单测行覆盖升至 **37.83% (1819/4808)**。
- **前端 AI 页面组件交互测试**：
  - 新增 `frontend/src/views/AiViews.spec.ts`（Vitest + jsdom），覆盖 `AiUsageView`（无密钥降级提示与统计窗口切换）、`StudyReportView`（报告生成、样本不足标注与 503 错误降级）、`AiPrepView`（课件/草稿加载与人工审核入库/驳回）。
  - 前端 `eslint`、`vue-tsc`、`vitest`（**10 个文件 30 项全通过**）与 `vite build`（0 告警）全部通过。
- **本机全栈 DeepSeek 真实 HTTP 闭环联调与缺陷修复（零密钥落盘）**：
  - 临时通过进程环境变量注入 DeepSeek Key 并挂载 `deploy/ai-provider.example.yml` 启动 `intelli-exam.jar`（MariaDB 10.11 + Redis），真实走通 HTTP 完整闭环：
    - R11：`POST /api/v1/ai/papers/blueprint` 返回合法 60 分钟试卷蓝图（`deepseek-chat`）；
    - R12：首次 `POST /api/v1/ai/reports/student` 实时生成（`cached=false`），二次请求触发 8 维缓存命中（`cached=true`，同 `traceId`）；实测中发现并修复 `LearningReportService` 缓存读取 `TINYINT(1)` 布尔列时的类型转换缺陷（`r.num("insufficientSample") == 1` → `r.yes("insufficientSample")`）；
    - R20：`GET /api/v1/ai/admin/overview` 与 `/calls` 真实核对 `totalCalls=2, success=2, tokens=755+497, confirmedCost=0.005486, todayQuotas=5`。
  - 挂载 JaCoCo 代理合并单测与本机全栈 API 回归数据，全后端行覆盖达到 **61.34% (2949/4808)**；核心算法分支覆盖维持 `[Assembly, Blueprint, Examiner, Optimizer, Quality]` **93.60%**、`[ExamClock]` **100.00%**、`[Marking]` **100.00%**。
- **CI 流水线与部署配置对齐**：
  - 使用 `scripts/contract.py` 规范化导出 `docs/04/openapi.json`（113 路径，移除临时 `servers` 并按 key 排序），验证 `--check docs/04/openapi.json` 100% 通过，并在 `.github/workflows/verify.yml` 中启用 `--check docs/04/openapi.json` 强校验。
  - 在 `deploy/compose.yaml` 中补齐零硬编码密钥的 AI 环境变量透传（`AI_BASE_URL`、`AI_API_KEY`、`AI_MODEL`、`SPRING_CONFIG_ADDITIONAL_LOCATION`）。

### 2026-12-20 UTC　R14、R19 与 DeepSeek 联调

- 从 `feature/exam` 的 `2a2e2fa` 恢复。MySQL 8.4.11 从 V13 升至 V15，逐文件比对 V1–V13，升级前后对 9 张既有业务表核对行数和内容摘要，均一致。
- R14 已验证建课和连续编辑、同名课程和班级选择、授权变化、五分钟过期、取消与确认并发、重复消息、断流回查及事务回滚。用例映射见 [T09–T14](06/cloud-checks.md)。R19 已验证引文及位置复核、多项折算、异常转人工、签认期间迟到的模型结果失效和签认记录对照。
- 通过 R20 在隔离环境使用合成样本。DeepSeek `deepseek-flash` 成功 7 次，输入 2355、输出 610 Token，按配置估算 0.009590 元。另一次连接失败未返回用量，费用待核对。单题建议 2 分，教师签认 1 分，实际记录为 1 分。多采分点样本的建议分别为 3、2、0 分，空白与注入样本均在调用前转人工。本机 Qwen3-4B 另跑通建课、改章及简答题建议。
- Maven verify 通过，JUnit 157 项通过，4 项可选测试跳过。前端 ESLint、类型检查、42 项 Vitest 和生产构建通过。无模型环境 56 项接口通过，模拟模型环境另覆盖 14 项，合计 70 项不同用例。系统 Chromium 两种环境合计覆盖 13 项不同用例。OpenAPI 125 路径、98 个模型，直连与开发代理校验通过。
- [JaCoCo 合并行覆盖](06/coverage.md) 为 91.72%。监控标签上限调整至 160，单次无模型回归已记录 113 种路径，模拟模型环境覆盖全部 12 条新增路径，未见数字 ID 展开。已验证 Compose 配置解析和隔离服务运行。
- [运行与数据授权说明](06/r14-r19.md) 包含付费测试的显式入口。默认不向外部服务发送真实答卷。尚无独立盲评或双评仲裁数据，不报告真实阅卷准确率。生产部署及目标规模压测未验证，备份恢复和正式交付材料按约定保留。
