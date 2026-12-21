"""仅向显式指定的本机开发实例发送验收请求，不记录口令和认证响应。"""
import json
import os
import secrets
from urllib.error import HTTPError
from urllib.parse import urlsplit, quote
from urllib.request import Request, ProxyHandler, build_opener

BASE = os.getenv("IE_TEST_URL", "http://127.0.0.1:8080") + "/api/v1"
if urlsplit(BASE).hostname not in {"127.0.0.1", "localhost", "::1"}:
    raise RuntimeError("仅针对隔离的本机实例执行")
OPENER = build_opener(ProxyHandler({}))
PASSWORD = secrets.token_urlsafe(16)
PREFIX = "it_" + secrets.token_hex(4)


class Client:
    def __init__(self, access=""):
        self.access = access

    def call(self, method, path, data=None, expect=200, headers=None, raw=False):
        fields = {"Content-Type": "application/json", **(headers or {})}
        if self.access:
            fields["Authorization"] = "Bearer " + self.access
        if data is not None and not isinstance(data, bytes):
            data = json.dumps(data, ensure_ascii=False).encode()
        req = Request(BASE + quote(path, safe='/%?&=+;,-_:@'), data=data, headers=fields, method=method)
        try:
            res = OPENER.open(req, timeout=60)
        except HTTPError as error:
            res = error
        with res:
            content = res.read()
            if raw and res.status == expect:
                return content
            body = json.loads(content)
            if res.status != expect:
                raise AssertionError((method, path, res.status, expect, body.get("code"),
                                      body.get("message"), body.get("traceId")))
            assert body["traceId"] and body["traceId"] == res.headers["X-Trace-Id"]
            if expect >= 400:
                assert body["code"] != "OK" and "stackTrace" not in body
                return body
            assert body["code"] == "OK"
            return body["data"]

    def get(self, path, **kw):
        return self.call("GET", path, **kw)

    def post(self, path, data=None, **kw):
        return self.call("POST", path, data, **kw)

    def put(self, path, data=None, **kw):
        return self.call("PUT", path, data, **kw)

    @staticmethod
    def login(account="admin", password=None):
        ticket = Client().post("/auth/login", {"account": account,
                                "password": password or os.environ["BOOTSTRAP_PASSWORD"]})
        return Client(ticket["accessToken"])

    def create_user(self, role, suffix, password=PASSWORD):
        account = PREFIX + suffix
        result = self.post("/users", {"account": account, "displayName": "合成" + suffix,
                                      "role": role, "password": password})
        return result["id"], Client.login(account, password)
