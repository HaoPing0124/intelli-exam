"""验证开发机 AI 配置边界，全程不联网，也不使用现有环境中的密钥。"""
from pathlib import Path
from secrets import token_hex
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch
import os
from scripts import dev


class AiProfileTest(TestCase):
    def test_model_profiles_are_loopback_only(self):
        for name in ('DB_HOST', 'SERVER_ADDRESS', 'MANAGEMENT_SERVER_ADDRESS', 'REDIS_HOST', 'MQ_HOST'):
            with self.subTest(name=name), self.assertRaises(SystemExit):
                dev.isolate_model({name: '0.0.0.0'})
        for field in ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS'):
            with self.subTest(field=field), self.assertRaises(SystemExit):
                dev.isolate_model({field: '-Die.ai.providers[0].base-url=https://example.com'})
        settings = dict(DB_HOST='localhost', SPRING_DATASOURCE_URL='other',
                        IE_AI_PROVIDERS_0_APIKEY='fake', DEEPSEEK_API_KEY='fake')
        dev.isolate_model(settings)
        self.assertEqual({'DB_HOST': 'localhost'}, settings)

    def test_non_server_processes_do_not_inherit_model_secrets(self):
        settings = {name: 'fake' for name in dev.AI_KEYS}
        settings.update(IE_AI_PROVIDERS_0_APIKEY='fake', SPRING_APPLICATION_JSON='{}', BACKEND_URL='local')
        self.assertEqual({'BACKEND_URL': 'local'}, dev.without_model_credentials(settings))

    def test_smoke_requires_its_own_key_and_ignores_overrides(self):
        with TemporaryDirectory() as tmp, patch.object(dev, 'ROOT', Path(tmp)):
            with self.assertRaises(SystemExit):
                dev.configure_deepseek({'AI_API_KEY': 'unused'})
            with self.assertRaises(SystemExit):
                dev.configure_deepseek({'DEEPSEEK_API_KEY': 'bad value'})
            key = 'sk-' + token_hex(22)
            settings = dict(DEEPSEEK_API_KEY=key, IE_AI_PROVIDERS_0_BASEURL='http://localhost:12345',
                            SPRING_APPLICATION_JSON='{}', SPRING_CONFIG_IMPORT='file:other.yml',
                            SPRING_CONFIG_ADDITIONAL_LOCATION='file:other.yml', AI_API_KEY='unused')
            dev.configure_deepseek(settings)
            self.assertEqual({'SPRING_CONFIG_ADDITIONAL_LOCATION', 'IE_SMOKE_DEEPSEEK_KEY'}, settings.keys())
            self.assertEqual(key, settings['IE_SMOKE_DEEPSEEK_KEY'])
            self.assertTrue(settings['SPRING_CONFIG_ADDITIONAL_LOCATION'].endswith('/deploy/deepseek-smoke.yml'))

    def test_rejects_exposed_key_file_and_symbolic_link(self):
        if os.name != 'posix':
            self.skipTest('检查 POSIX 文件权限')
        with TemporaryDirectory() as tmp, patch.object(dev, 'ROOT', Path(tmp)):
            directory = Path(tmp) / '.secrets'
            directory.mkdir(mode=0o700)
            path = directory / 'deepseek.key'
            path.write_text('sk-' + token_hex(20), encoding='ascii')
            path.chmod(0o644)
            with self.assertRaises(SystemExit):
                dev.configure_deepseek({})
            path.chmod(0o600)
            settings = {}
            dev.configure_deepseek(settings)
            self.assertIn('IE_SMOKE_DEEPSEEK_KEY', settings)
            path.rename(directory / 'other')
            path.symlink_to('other')
            with self.assertRaises(SystemExit):
                dev.configure_deepseek({})
