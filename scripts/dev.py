"""开发环境统一入口。只接受本仓独立配置，不用 shell 执行 .env 内容。"""
from pathlib import Path
from urllib.parse import urlsplit
import os
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
os.chdir(ROOT)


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
        if urlsplit(env[key]).hostname not in ('localhost', '127.0.0.1', '::1'):
            sys.exit(f'{key} 必须指向本机')
    if env.get('IE_ISOLATED_TEST') != 'true':
        sys.exit('仅限明确隔离的合成数据测试环境')
    return env


def main():
    command, *args = sys.argv[1:] or ['help']
    env = config()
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
        'e2e': (frontend, ['npm', 'run', 'e2e', '--']),
        'contract': (ROOT, [sys.executable, 'scripts/contract.py', '--base', env['IE_TEST_URL'],
                            '--proxy', env['IE_UI_URL'], '--output', 'artifacts/openapi.json',
                            '--check', 'docs/04/openapi.json']),
    }
    if command not in actions:
        sys.exit('用法: python3 scripts/dev.py ' + '|'.join(actions))
    cwd, argv = actions[command]
    if command in ('ui', 'e2e') and os.name == 'nt':
        argv[0] = 'npm.cmd'
    if command == 'ui':
        # Vite 只需目标地址，避免把整套后端配置交给前端插件。
        env = {**os.environ, 'BACKEND_URL': env['BACKEND_URL']}
    if command == 'e2e':
        env = {**os.environ, **{k: env[k] for k in ('IE_UI_URL', 'BOOTSTRAP_PASSWORD')}}
    if os.name != 'nt':
        os.chdir(cwd)
        os.execvpe(argv[0], argv + args, env)
    sys.exit(subprocess.call(argv + args, cwd=cwd, env=env))


if __name__ == '__main__':
    main()
