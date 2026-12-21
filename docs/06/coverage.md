# 后端覆盖率复现

使用 JDK 21 和仓库锁定的 JaCoCo 0.8.16。统计包括没有单测的模块。每次从相同源码编译，排除旧 exec、旧字节码和不一致的测试版本。报告基于类文件逐个分析，不把不同模块百分比取平均。

```sh
(cd backend && ./mvnw -B -ntp verify)
scripts/coverage.sh
```

为真实 HTTP 和浏览器流程采集额外执行数据时，先保证目标文件为新文件，只在隔离测试环境运行。

```sh
mkdir -p artifacts
export JAVA_TOOL_OPTIONS="-javaagent:$HOME/.m2/repository/org/jacoco/org.jacoco.agent/0.8.16/org.jacoco.agent-0.8.16-runtime.jar=destfile=artifacts/it.exec,includes=cn.intelliexam.*"
python3 scripts/dev.py server
```

在其他终端执行接口和浏览器回归。服务正常停止后（Ctrl+C，不能直接强杀）取消当前终端的 JAVA_TOOL_OPTIONS，并执行 `scripts/coverage.sh artifacts/it.exec`。JaCoCo 会合并同一类执行过的探针，重复命中的行只计一次。脚本使用 Wrapper 拉取到本地仓库的 ASM 和 JaCoCo，非默认仓库设置 MAVEN_REPO。

## 2026-12-20 UTC 联调结果

完成一次 Maven verify 后，使用同一个 JAR 分两次启动后端，每次指定独立的 JaCoCo 输出文件。无模型环境跑完整接口集与阅卷浏览器场景，模拟模型环境跑助手和阅卷接口与浏览器场景。各服务正常退出后运行以下命令，具体用例见 [AI 工作流](r14-r19.md)。

```sh
sh scripts/coverage.sh artifacts/offline.exec artifacts/fixture.exec
```

|后端范围|仅 JUnit 行覆盖|合并后行覆盖|
|---|---|---|
|全部模块|2549 / 5796（43.98%）|5316 / 5796（91.72%）|
|ai/assistant|390 / 630（61.90%）|616 / 630（97.78%）|
|ai/rubric|319 / 328（97.26%）|328 / 328（100.00%）|
|ai/gateway|295 / 385（76.62%）|351 / 385（91.17%）|

合并后组卷分支为 483 / 516（93.60%），ExamClock 为 18 / 18，Marking 为 34 / 34。没有合并外部付费调用或旧版服务的覆盖文件。行覆盖度只反映已执行的代码行，评分准确性需另用独立盲评或仲裁样本评估。

## 历史基线

|范围|测试分子和分母|单测结果|目标|
|---|---|---|---|
|全后端行|890 / 3499|25.44%|75%|
|Assembly、Blueprint、Examiner、Optimizer、Quality 分支|483 / 516|93.60%|90%|
|ExamClock 分支|18 / 18|100%|90%|
|Marking 分支|34 / 34|100%|90%|

上表来自 2026-12-18 UTC 主仓集成构建，60 项 JUnit 通过，1 项可选实验跳过。三算法单独实验未纳入这张表。计时和判分统计对象是领域计算类，控制器、事务服务和消息监听器仍计入全后端。
