# 在独立开发库启动

从仓库根目录执行，需 Python 3.12、JDK 21（含 javac）、Node 24.24、Docker Compose v2。只操作新建合成库，切勿把 .env.dev 指向生产。首次联网安装依赖，保留 Maven 与 npm 校验。

```sh
python3 scripts/init_env.py --dev
python3 -m venv .venv
.venv/bin/pip install -r tests/requirements.txt
python3 scripts/dev.py infra
(cd backend && ./mvnw -B -ntp verify)
(cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build)
```

分别在两个终端执行 `python3 scripts/dev.py server` 和 `python3 scripts/dev.py ui`。打开 http://127.0.0.1:5173 ，首次空库使用 admin 与本机 .env.dev 的 BOOTSTRAP_PASSWORD。Flyway 只新增迁移，已初始化后修改引导口令不会重设账号。API 为 http://127.0.0.1:18085/api/v1/health ，管理端口 19085，均仅用于开发。使用项目现有管理员生成测试账号将写入数据。

```sh
.venv/bin/python scripts/dev.py contract
.venv/bin/python scripts/dev.py api
python3 scripts/dev.py e2e
```

浏览器默认查找 Chrome 和 Edge。只有系统 Chromium 时执行 `PLAYWRIGHT_CHROMIUM_EXECUTABLE=/usr/bin/chromium python3 scripts/dev.py e2e`，仅记录实际执行的浏览器。API 用例需稳定的数据库、消息消费者和系统时钟，避免与满载压测同时执行。契约不一致时检查 artifacts/openapi.json 和 docs/04/openapi.json 的差异，核对权限后再更新。

`python3 scripts/dev.py status` 查看服务。应用在各自终端按 Ctrl+C 停止，`python3 scripts/dev.py stop` 停中间件并保留数据卷。若提示连接失败，查看 `docker compose --env-file .env.dev -f deploy/infra.yaml -f deploy/local.yaml logs --tail=50`，分享前清除凭据。若端口被占用，调整 .env.dev 的端口及对应 URL，勿直接终止不明服务。云环境若已有 VFS 存储空间问题，可独立运行 SeaweedFS 并仅执行 `python3 scripts/dev.py infra db redis broker`。检查匿名访问私有桶为 403，再跑附件用例。

## 容器集成验证入口

独立于开发库，在新目录执行 `python3 scripts/init_env.py`，再执行 `docker compose --env-file .env -f deploy/compose.yaml up -d --build --wait`。目标为 http://127.0.0.1:18080 ，仅发布 Nginx 回环端口。若修改 WEB_PORT 同步调整 ALLOWED_ORIGINS，外部部署须配置受信 HTTPS 及确切来源。用相同的 compose 参数改用 ps、logs 或 stop。当前容器全量构建与恢复验证状态以进度文件为准。
