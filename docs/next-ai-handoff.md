# IntelliExam 接续开发说明

2026-12-19 · 分支 `feature/exam` · 业务检查点 `e1b64e1` · 运维工具 `8539c65`

## 给接手 AI 的任务

继续开发智考云，先读本页、`docs/01/IntelliExam-v2.0.md` 和 `docs/progress.md` 最新记录。以 V2.0 为需求基线，按下面的最新范围做真实实现、联调和分阶段提交。旧交接里的“下一步”与本页不同时，以本页为准。尽量节约用户额度，只报告关键结果和阻塞。

**本次明确留空两项，等用户以后把最新版交回原助手补全。**

1. **R14 及 R20 中的操作助手安全执行**。暂不开发或接入对话建课、工具执行、操作计划、确认、消歧、幂等回执和 AssistantDrawer。保留现有普通课程、班级、知识点、题库服务及权限。T11–T14 标记预留。
2. **R19 辅助阅卷的证据校验与教师签认衔接**。暂不接入模型评分、采分项证据、建议分、复核排序、建议采纳和相关写入。保留 R07 已有人工阅卷与签认，不能删除、弱化或自动代签。R03 现有评分表数据也要保持兼容。

**另行暂缓** 正式交付文档、答辩材料、PPT、备份和恢复。只增量写进度、测试证据及必要的接口变更说明。默认切屏仅提醒，保留教师显式选用的原有阈值交卷策略，差异见 `docs/decisions/002-switch-policy.md`。不得随意调整考试公平性、隐私和核心权限。付费、使用个人密钥、不可逆操作或重大规则变化先征得用户确认。

## 从哪个版本开始

用户仓库为 `https://github.com/HaoPing0124/intelli-exam.git`。本次最后核对的远端分支停在 `25dde26`，本地更新尚未推送，云环境认证返回 HTTP 401。**不要只克隆远端旧分支，也不要切到 main 从头做。** 交接包中 `intelli-exam/` 是可读源码快照，`feature-exam.bundle` 含该分支完整历史。推荐在解压后的目录执行以下命令，创建新的开发目录。

```sh
git clone -b feature/exam ./feature-exam.bundle work
cd work
git remote set-url origin https://github.com/HaoPing0124/intelli-exam.git
git status -sb
git log -10 --oneline
git merge-base --is-ancestor 25dde26 HEAD
git merge-base --is-ancestor 8539c65 HEAD
```

有 GitHub 连接后先 fetch 并核对真实远端。若两端分叉，保留双方改动、合并核验。只允许向上述仓库的 `feature/exam` 正常非强制推送。未获远端写权限时交回最新 bundle 和分支头，不要索取明文密码。不得提交真实密钥、答卷、私有附件、数据库或日志。

**数据库特别注意**　交接源码只包含 Flyway V1–V10。原云电脑的临时合成库在暂停前已运行过实验性 V11–V13，相关服务已停、草稿已隔离。请在全新的独立库和数据卷启动交接版，勿复用原云库、勿删库、勿改历史迁移或用 repair 掩盖差异。后续按交接版最新迁移向上编号，原助手回归时会按你交回的版本重新协调编号。不要复制本机旧 target 或 .env.dev。

## 已经具备的功能与证据

|范围|当前可用内容|待核实项|
|---|---|---|
|R01–06|身份与权限、课程班级、题库和导入、组卷冻结、考试、断线恢复、冲突、接管、交卷回执|多实例、负载及故障下的行为|
|R07–09|教师人工签认、改分审计、公布、统计、学生查分、错题重练|在目标 Chrome、Edge 重跑整条业务链|
|R15–16、R21|冻结卷白名单两级缓存、截止扫描、Outbox、监考 WebSocket、公告、延时、强收、运维页|缓存与消息停机恢复、批量过期、重启与跨实例对账|
|R17|规则求解与遗传优化、质量报告、实验 CSV|接 R11 并复验真实库存。300 次实验含不可行与超时，145 份合法卷已独立验卷|
|R13、R22|本机开发入口、容器配置、监控采集与仪表盘、覆盖率和只读对账脚本|完整 Compose、监控运行、负载对照、CI 和覆盖率补齐|

本次隔离环境为 2 vCPU、8 GiB、磁盘约 7.9 GiB。已跑后端单测 60 项通过，另 1 项实验默认跳过并单独执行。前端 20 项单测、lint、类型检查及构建通过。真实 API 44 项通过，契约核对 97 条路径。系统 Chromium 复测 10/10 通过，包含断网重连、双窗口、接管、超时、监考和交卷到查分复习。云端未复跑品牌 Chrome 与 Edge。一次只读对账有 28 份回执、9 份已出成绩、19 份待人工阅卷，未发现不一致。单测行覆盖 25.44%，组卷分支 93.60%，计时与判分分支均 100%，尚未证明后端整体达到 75%。以上是分阶段结果，不含已隔离的 AI 草稿。监控仅预检配置，不能据此宣称生产验收完成。

## 接手顺序与完成条件

1. **先复现基线**。按 `docs/07/local.md` 在全新环境安装 JDK 21、Node 24.24、Python 3.12 和 Docker Compose v2。用 `python3 scripts/init_env.py --dev` 生成隔离配置，运行 `python3 scripts/dev.py infra`，后端 `./mvnw -B -ntp verify`，前端 `npm ci`。分别启动 `python3 scripts/dev.py server` 与 `python3 scripts/dev.py ui`。核对 18085 后端、19085 管理端和 5173 前端代理。首次运行需要可访问镜像和依赖源。原环境因 VFS 空间有限，SeaweedFS 用本机二进制，不能直接假设全套容器可用。
2. **R20 通用模型网关**。在 exam-ai 内只实现其余模块需要的结构化生成、流式输出、向量、供应商约束、预算及配额、调用审计和管理员用量。交接包 `reference-only/gateway/` 附独立参考实现，目录按仓库相对路径排列，5 项本地模拟单测通过。先审查再合并，核对迁移版本与依赖，不要复制其他 AI 目录。管理员配置与真实供应商未验。默认无密钥可启动并降级，先用本地固定输出、畸形输出和超时测试，区分模拟和实测。保留未来两个模块可用的扩展接口，禁止让模型直接写库。
3. **R11 自然语言组卷**。从 `frontend/src/views/teacher/PapersView.vue` 和 `backend/exam-paper` 入手，先展示可编辑蓝图、歧义和默认值，教师确认后调用原规则引擎。验库存冲突、无权限题目、种子复现和不可用时手动组卷。
4. **R18、R10 课件检索和出题**。复用 DocumentReader、ObjectStore、QuestionRules、QuestionService。实现文档版本、私有存储、索引切换、片段定位、权限预过滤与展示时重验。验证伪造引文、跨课重名、撤权删除、扫描件和提示注入。四题型结构化草稿须可编辑，人工审核后才入库。这里的资料出处与预留的学生作答评分证据分开。
5. **R12 学情报告**。复用 exam-analysis 的已授权真实统计，教师与学生分开。数字由后端指标 ID 渲染，检查样本不足、保密期、缓存隔离和撤权。失败仍可看原有图表，禁止向模型发送完整学生答卷。
6. **R15、R16、R21、R22 稳定性**。先小规模故障回归，再按 V2.0 第 10、13 节跑独立压测。只用本地授权合成数据。1 万账号、5 万题、1000 在线，60 秒入场、持续 10 分钟人均每 10 秒保存、30 秒交卷。另测 500 人 10 秒入场和已入场 500 人 10 秒交卷。对照平台/虚拟线程和三种缓存模式，注入 Redis、RabbitMQ 中断、重复投递、重启及重连。记录发起、完成、掉落、超时、P95/P99、资源与判分积压，逐人核对已确认答案、唯一回执和最终分数。`scripts/reconcile.py` 只做聚合检查。包中 `reference-only/load/` 仅含未联调的本机建号和登录辅助脚本，未实现 k6 场景。先检查隔离条件再运行。资源不足就记录实际规模及差距。
7. **R13 工程回归**。核对监控实际采集、容器全量启动、CI、授权路由、窄屏、构建体积和异常恢复。补齐 T01–T10 中本次范围的缺项，保持核心分支覆盖 ≥90%，整体行覆盖目标 ≥75%。不要把暂缓项或未跑过的测试记为通过。

## 验证与交回

从仓库根目录运行。接口与浏览器用例分开跑，避免与压测争用登录限流和短考试窗口。

```sh
(cd backend && ./mvnw -B -ntp verify)
(cd frontend && npm run lint && npm run typecheck && npm test && npm run build)
.venv/bin/python scripts/dev.py contract
.venv/bin/python scripts/dev.py api
python3 scripts/dev.py e2e
python3 scripts/reconcile.py
python3 tests/performance/r17/check.py
sh scripts/coverage.sh
git diff --check
```

每个可验证阶段用中文 Conventional Commits，更新 `docs/progress.md`。交回最新分支、提交号、迁移列表、接口变化、测试命令与通过/失败/跳过数、仍未完成项。可用 `git bundle create ../new-feature-exam.bundle feature/exam` 和 `git bundle verify ../new-feature-exam.bundle`。最后明确写出 **R14 安全执行与 R19 辅助阅卷留给原助手**，并列明最新网关契约、权限点、课程写入接口、评分表/签认接口及下一个可用迁移号，便于后续接回。
