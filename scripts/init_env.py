"""仅创建新配置，不改已有秘钥，不向终端打印任何随机值。"""
import argparse
import base64
import os
from pathlib import Path
import secrets


def generate(dev=False):
    values = {key: secrets.token_hex(20) for key in (
        'DB_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'REDIS_PASSWORD', 'MQ_PASSWORD',
        'BOOTSTRAP_PASSWORD', 'S3_SECRET_KEY', 'GRAFANA_PASSWORD')}
    values.update(
        JWT_SECRET=base64.b64encode(secrets.token_bytes(48)).decode(),
        S3_ACCESS_KEY=secrets.token_hex(10),
        ALLOWED_ORIGINS='http://127.0.0.1:5173,http://localhost:5173' if dev else 'http://127.0.0.1:18080',
        S3_ENDPOINT='http://127.0.0.1:18335' if dev else 'http://storage:8333',
        OPENAPI_ENABLED=str(dev).lower(),
    )
    if dev:
        values.update(DB_PORT='13385', REDIS_PORT='16385', MQ_PORT='15685',
                      SERVER_PORT='18085', MANAGEMENT_PORT='19085',
                      BACKEND_URL='http://127.0.0.1:18085', IE_TEST_URL='http://127.0.0.1:18085',
                      IE_UI_URL='http://127.0.0.1:5173', IE_ISOLATED_TEST='true')
    for line in Path('.env.example').read_text(encoding='utf-8').splitlines():
        key, sep, value = line.partition('=')
        yield key + sep + values.pop(key, value)
    for key, value in values.items():
        yield key + '=' + value


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='在仓库根目录生成私有配置')
    parser.add_argument('--dev', action='store_true', help='本地合成数据测试环境 .env.dev')
    options = parser.parse_args()
    dest = '.env.dev' if options.dev else '.env'
    content = '\n'.join(generate(options.dev)) + '\n'
    try:
        with os.fdopen(os.open(dest, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'w', encoding='utf-8') as f:
            f.write(content)
    except FileExistsError:
        parser.exit(1, f'{dest} 已存在，已保留原配置。\n')
    print(f'已生成 {dest}，请妥善保管，禁止提交。')
