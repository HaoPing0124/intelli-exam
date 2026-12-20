"""仅供开发机终端录入个人测试密钥。不会启动服务、调用供应商或显示密钥。"""
from getpass import getpass, GetPassWarning
from pathlib import Path
import os
import re
import sys
import warnings

KEY_FILE = Path(__file__).resolve().parents[1] / '.secrets' / 'deepseek.key'


def main():
    if not sys.stdin.isatty():
        sys.exit('请在本机交互终端运行。')
    warnings.filterwarnings('error', category=GetPassWarning)
    try:
        value = getpass('粘贴 DeepSeek API Key 后按回车（输入隐藏） ').strip()
    except (GetPassWarning, EOFError, KeyboardInterrupt):
        sys.exit('未录入密钥。')
    if not re.fullmatch(r'sk-[A-Za-z0-9_-]{13,253}', value):
        sys.exit('格式异常，未保存。')
    folder = KEY_FILE.parent
    folder.mkdir(mode=0o700, exist_ok=True)
    if folder.is_symlink() or os.name == 'posix' and folder.stat().st_mode & 0o077:
        sys.exit('请使用仅本人可访问的 .secrets 目录。')
    try:
        fd = os.open(KEY_FILE, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
    except FileExistsError:
        sys.exit('已有密钥文件，本次未覆盖。')
    with os.fdopen(fd, 'w', encoding='ascii') as target:
        target.write(value)
    print('已保存到当前工作区受保护的 .secrets 目录。不会写入 Git 或上传到模型供应商以外的地址。')


if __name__ == '__main__':
    main()
