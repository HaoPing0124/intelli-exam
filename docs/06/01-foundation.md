# 01 工程启动验证

2026-12-18，Windows 11，版本见 [选型记录](../decisions/001-stack.md)。初始输入为空数据库 intelliexam。数据库、Redis、RabbitMQ 分别监听本机 13385、16385、15685。使用本地随机配置，未提交任何密钥。

|命令或请求|实际结果|
|---|---|
|backend 下 mvnw.cmd -B -ntp verify|12 个构建单元成功，ProtocolTest 3 项通过。exam-common/target/site/jacoco 生成报告|
|java -jar backend/exam-boot/target/intelli-exam.jar|Flyway 从空库执行 V1，应用日志显示启动 8.216 秒|
|frontend 下 npm run lint、npm test、npm run build|通过，Vitest 3 项，生产构建成功。npm audit 复查 0 项|
|python scripts/contract.py --base http://127.0.0.1:18085 --proxy http://127.0.0.1:15173|直连 04:44:29.969Z，代理 04:44:30.015Z，追踪头与正文一致，生成 [OpenAPI](../04/openapi.json)|
|GET /api/v1/users 未带身份|401 UNAUTHENTICATED，未返回个人数据|
|GET http://127.0.0.1:19085/actuator/health|UP|

## 自审、问题与回归

- 中文工作路径触发 JaCoCo 原生代理错误。直接用绝对路径复现 FileNotFoundException，改为在每个模块下相对写入 target/jacoco.exec 后验证报告存在。单测通过不能替代覆盖率检查。
- 字体包只发布 index.css 等入口，修正引用后生产构建通过。Vitest 沙箱创建子进程被拒，切为 threads 后在沙箱内通过。
- 基线阶段只暴露无敏感信息的数据库时间，管理端口独立。尚无远程 CI、容器和业务验收结果。下一步 R01。
