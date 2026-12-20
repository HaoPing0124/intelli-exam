"""开发环境统一入口。只接受本仓独立配置，不用 shell 执行 .env 内容。"""
from pathlib import Path
from urllib.parse import urlsplit
import os
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
os.chdir(ROOT)
LOOPBACK = ('localhost', '127.0.0.1', '::1')
AI_KEYS = ('IE_SMOKE_DEEPSEEK_KEY', 'IE_LIVE_AI_KEY', 'DEEPSEEK_API_KEY', 'AI_API_KEY', 'AI_KEY', 'OPENAI_API_KEY')


def config():
    env = os.environ.copy()
    path = ROOT / '.env.dev'
    if not path.is_file():
        sys.exit('请先执行 python3 scripts/init_env.py --dev')
    for line in path.read_text(encoding='utf8').splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        key, sep, value = line.partition('=')
        if not sep or not re.fullmatch('[A-Z][A-Z_0-9]*', key) or key in {
            'PATH', 'LD_PRELOAD', 'JAVA_TOOL_OPTIONS', 'NODE_OPTIONS', 'PYTHONPATH'
        }:
            sys.exit('请检查 .env.dev 配置项')
        env[key] = value
    for key in ('IE_TEST_URL', 'IE_UI_URL', 'BACKEND_URL'):
        if urlsplit(env[key]).hostname not in LOOPBACK:
            sys.exit(f'{key} 必须指向本机')
    if env.get('IE_ISOLATED_TEST') != 'true':
        sys.exit('仅限明确隔离的合成数据测试环境')
    return env


def isolate_model(env):
    # 防止误将本机样例与现有外部供应商、其他数据库或非回环监听配置合并。
    for name in ('SERVER_ADDRESS', 'MANAGEMENT_ADDRESS', 'MANAGEMENT_SERVER_ADDRESS',
                 'DB_HOST', 'REDIS_HOST', 'MQ_HOST'):
        if name in env and env[name] not in LOOPBACK:
            sys.exit(f'模型联调要求 {name} 指向本机')
    for name in ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS'):
        if re.search(r'-D(?:ie[.]ai|spring[.]|server[.]|management[.])', env.get(name, ''), flags=re.I):
            sys.exit(f'模型联调不接受 {name} 中的应用配置覆盖')
    for name in list(env):
        if name in AI_KEYS or name.startswith(('IE_AI_', 'SPRING_')):
            del env[name]


def without_model_credentials(env):
    return {k: v for k, v in env.items() if k not in AI_KEYS and not k.startswith('IE_AI_')
            and k != 'SPRING_APPLICATION_JSON'}


def configure_deepseek(env):
    # 显式选择的本机合成联调。密钥只进入后端进程，不放在命令行、前端或测试配置中。
    key = env.get('DEEPSEEK_API_KEY', '').strip()
    if not key:
        path = ROOT / '.secrets' / 'deepseek.key'
        if not path.is_file() or path.is_symlink() or path.parent.is_symlink():
            sys.exit('未设置 DEEPSEEK_API_KEY。请在交互终端运行 python3 scripts/deepseek_key.py')
        if os.name == 'posix' and (path.stat().st_mode | path.parent.stat().st_mode) & 0o077:
            sys.exit('密钥目录和文件必须仅本人可访问')
        key = path.read_text(encoding='ascii').strip()
    if not re.fullmatch(r'sk-[A-Za-z0-9_-]{13,253}', key):
        sys.exit('DeepSeek 密钥格式异常')
    isolate_model(env)
    env['IE_SMOKE_DEEPSEEK_KEY'] = key
    env['SPRING_CONFIG_ADDITIONAL_LOCATION'] = (ROOT / 'deploy/deepseek-smoke.yml').as_uri()


def main():
    command, *args = sys.argv[1:] or ['help']
    env = config()
    if command == 'server-fixture':
        if args:
            sys.exit('本机夹具模式不接受额外参数')
        isolate_model(env)
        env['SPRING_APPLICATION_JSON'] = (ROOT / 'tests/fixtures/ai-local.json').read_text(encoding='utf8')
        command = 'server'
    if command == 'server-deepseek':
        if args:
            sys.exit('隔离联调不允许附带配置覆盖参数')
        configure_deepseek(env)
        command = 'server'
    frontend = ROOT / 'frontend'
    compose = ['docker', 'compose', '--env-file', '.env.dev', '-f', 'deploy/infra.yaml', '-f', 'deploy/local.yaml']
    java = str(Path(env['JAVA_HOME']) / 'bin/java') if env.get('JAVA_HOME') else 'java'
    actions = {
        'infra': (ROOT, [*compose, 'up', '-d', '--wait']),
        'status': (ROOT, [*compose, 'ps']),
        'stop': (ROOT, [*compose, 'stop']),
        'server': (ROOT, [java, '-jar', 'backend/exam-boot/target/intelli-exam.jar']),
        'ui': (frontend, ['npm', 'run', 'dev']),
        'api': (ROOT, [sys.executable, '-m', 'unittest', 'discover', '-s', 'tests/api', '-v']),
        'deepseek-smoke': (ROOT, [sys.executable, 'tests/live/ai_workflows.py']),
        'e2e': (frontend, ['npm', 'run', 'e2e', '--']),
        'contract': (ROOT, [sys.executable, 'scripts/contract.py', '--base', env['IE_TEST_URL'],
                            '--proxy', env['IE_UI_URL'], '--output', 'artifacts/openapi.json',
                            '--check', 'docs/04/openapi.json']),
    }
    if command not in actions:
        sys.exit('用法: python3 scripts/dev.py ' + '|'.join(actions) + '|server-fixture|server-deepseek')
    cwd, argv = actions[command]
    if command in ('ui', 'e2e') and os.name == 'nt':
        argv[0] = 'npm.cmd'
    if command == 'deepseek-smoke':
        env = {k: env[k] for k in ('PATH', 'IE_TEST_URL', 'BOOTSTRAP_PASSWORD', 'IE_ISOLATED_TEST')}
    if command == 'ui':
        # Vite 只需目标地址，避免把整套后端配置交给前端插件。
        env = {**os.environ, 'BACKEND_URL': env['BACKEND_URL']}
    if command == 'e2e':
        env = {**os.environ, **{k: env[k] for k in ('IE_UI_URL', 'BOOTSTRAP_PASSWORD')}}
    if command != 'server':
        env = without_model_credentials(env)
    if os.name != 'nt':
        os.chdir(cwd)
        os.execvpe(argv[0], argv + args, env)
    sys.exit(subprocess.call(argv + args, cwd=cwd, env=env))


if __name__ == '__main__':
    main()
