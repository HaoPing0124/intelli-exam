# 云端验收台账

基准为 feature/exam 的 25dde26（含 5a8f1bf）。Debian 13，2 vCPU、8 GiB cgroup、7.9 GiB 文件系统，Amazon Corretto 21.0.13.1、Wrapper 3.9.16、Node 24.24.0、Python 3.12、Docker 29.9.2（VFS）。当前交接后的执行记录以 docs/progress.md 的最新日期为准。下表给出最小复核点，未覆盖的子条件仍待验证。

|组|复核入口|主要输入与通过条件|
|---|---|---|
|T01|tests/api/test_identity.py、test_courses.py、test_grading.py|普通账号越权、换课或换成绩 ID 须拒绝|
|T02|test_import.py、test_questions.py、test_papers.py|错误行、无效选项、富文本、旧卷和私有图片隔离|
|T03|exam-paper 单测、test_papers.py、test_r17.py|42 题样卷、配额冲突、库存快照与种子复现|
|T04|ExamClockTest、test_attempts.py|左闭右开、迟到与超时，需另核对客户端时钟偏移|
|T05|frontend/e2e/exam.spec.ts、test_attempts.py|刷新、离线、双标签、版本冲突及提交后拒写|
|T06|test_attempts.py、test_proctor.py|重复提交与强制收卷竞争，核对唯一回执|
|T07|test_grading.py、test_analysis.py|80、50、缺考，及格线 60，均值 65，发布前后对照及改分审计|
|T08|verify_delivery.py、PaperCacheTest|旧重投脚本受原机配置限制，真实停机、重启与对账待测|
|T09|exam-ai|尚未验证无密钥、非法输出、资料注入和超时降级|
|T10|frontend/e2e/*.spec.ts|各角色真实业务链，须分别记录浏览器品牌和结果|
|T11|助手与常规课程接口|待做，建课、改名与三章节，重登核对|
|T12|助手消歧|待做，疑问、否定、同名与跨页歧义不误写|
|T13|助手授权|待做，越权、伪造确认、过期卡片均不写入|
|T14|助手可靠性|待做，同键去重、断流、复合事务回滚和离线表单|

## 复现说明

运行 [本地指南](../07/local.md) 中的安装与测试命令。接口脚本在 tests/api 下，测试类的 setUpClass 准备隔离数据，测试方法给出请求顺序及期望值。采集结果时以实际运行次数、失败和跳过分别计数，不将参数断言数、不同浏览器和实验样本数累加成独立用例数。

Docker VFS 在拉取第四个多层镜像时曾用尽空间。本机仅对本轮新下载、未启动的官方 MySQL 和 RabbitMQ 通过 docker export/import 生成单层临时镜像，按原 Config 恢复 Env、Entrypoint、Cmd。SeaweedFS 用官方 Linux 4.58 二进制，SHA-256 为 3cb3b788cd8fee3405599af32ac06a47f19d9087b4beed57239befe765f2b7d7。匿名访问私有桶返回 403。复现时正常使用 compose 默认上游镜像即可。本机联调不能代表整套容器部署已通过。
