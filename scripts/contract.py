"""从正在运行的服务导出接口，对齐方法、URL 和请求追踪协议。"""
import argparse
import json
from pathlib import Path
from urllib.request import urlopen


def load(url):
    with urlopen(url, timeout=25) as response:
        return json.load(response), response.headers


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="http://127.0.0.1:8080")
    parser.add_argument("--output", type=Path, default=Path("docs/04/openapi.json"))
    parser.add_argument("--proxy")
    parser.add_argument("--check", type=Path)
    args = parser.parse_args()
    for origin in filter(None, (args.base, args.proxy)):
        health, headers = load(origin + "/api/v1/health")
        assert health["traceId"] == headers["X-Trace-Id"]
        assert health["code"] == "OK" and health["data"]["serverTime"].endswith("Z")
        print(origin, health["data"]["serverTime"], health["traceId"])
    spec, _ = load(args.base + "/v3/api-docs")
    assert "get" in spec["paths"]["/api/v1/health"]
    spec.pop("servers", None)  # 不记录开发机的临时地址
    args.output.parent.mkdir(exist_ok=True, parents=True)
    args.output.write_text(json.dumps(spec, indent=2, ensure_ascii=False, sort_keys=True) + "\n", encoding="utf8")
    if args.check and json.loads(args.check.read_text(encoding="utf8")) != spec:
        raise SystemExit("接口发生变化，请对比产物，复核授权与兼容性并更新契约")
    print(len(spec["paths"]), "paths", args.output)


if __name__ == "__main__":
    main()
