# 001　依赖、执行环境和适配

基线第 03 节要求在推荐分支停止安全维护时改用受支持的兼容分支。[Spring Boot 3.5.16 公告](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)标明该系列开源支持终止。[Spring AI 升级说明](https://docs.spring.io/spring-ai/reference/upgrading/spring-ai-2-1.html)给出 Boot 4.2 与 AI 2.1 的组合。本仓库固定 Boot 4.2.1、Spring AI 2.1.1、Springdoc 3.3.0、MyBatis-Plus Boot4 3.5.19、JDK 21.0.13、Maven 3.9.16。随 Boot 使用 Jackson 3、JUnit Jupiter 平台。代价是旧版示例的导包和自动配置不可直接沿用。普通实体适用 MyBatis-Plus，事务锁和投影明确使用 Spring JDBC 和参数化 SQL。

本机 Node 24.11.1 低于部分前端工具的最低补丁，项目改为独立 Node 24.24.0。组件版本以 package-lock.json 为准。前端使用 Vue 单工程、Element Plus 和 Phosphor，拉丁字体 Plus Jakarta Sans 本地打包。保留键盘焦点、减少动态效果、高对比度文本和窄屏操作区。

## 复用及验证边界

- [Maven Wrapper](https://github.com/apache/maven-wrapper) 3.3.4 的 only-script 发行包，Apache-2.0，脚本保留原始声明，下载的 Maven 包用 SHA-256 校验。
- [Vue](https://github.com/vuejs/core)、[Element Plus](https://github.com/element-plus/element-plus)、[TipTap](https://github.com/ueberdosis/tiptap)、[Phosphor](https://github.com/phosphor-icons/vue) 采用 MIT 组件，字体按 OFL-1.1 分发。保留锁文件，交付前提取发行包许可。
- [RabbitMQ Windows](https://github.com/rabbitmq/rabbitmq-server) 4.4.2 与 Erlang 28.5.0.10 使用官方发布包，在临时目录解压，绑定回环。开发机 [Redis Windows 移植版](https://github.com/redis-windows/redis-windows) 8.12.2 只用于隔离联调。二进制未纳入仓库。开发机结果不能替代 Linux 容器压测。
- WSL 无法启动时采用本机独立 MySQL Community 8.4.11，单独目录、账号和端口。禁止向已有服务导入演示数据。合成数据和外部 AI 授权分别控制。
