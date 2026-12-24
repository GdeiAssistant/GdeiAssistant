import asyncio
import json
import logging
from pathlib import Path
from unittest.mock import AsyncMock, patch

import httpx
import pytest

from adapters.qiangzhi.app.errors import AdapterError, Code
from adapters.qiangzhi.app.main import create_app

CONTRACT = Path(__file__).parents[1] / "contract"
TOKEN = "x" * 32
AUTH = {"X-Adapter-Token": TOKEN}
HOST = "campus.example.invalid"


def example(name):
    return json.loads((CONTRACT / f"{name}.json").read_text())


RESULTS = {name: example(name + "-response") for name in ("session", "grades", "schedule")}


@pytest.fixture(autouse=True)
def settings(monkeypatch):
    monkeypatch.setenv("QIANGZHI_ADAPTER_TOKEN", TOKEN)
    monkeypatch.setenv("QIANGZHI_ALLOWED_HOSTS", f" {HOST.upper()}, {HOST}:8443 ")
    monkeypatch.delenv("QIANGZHI_TIMEOUT_SECONDS", raising=False)


@pytest.fixture
def runner():
    return AsyncMock()


@pytest.fixture
def app(runner):
    return create_app(runner)


def request(app, path, method="POST", headers=AUTH, **kwargs):
    async def run():
        transport = httpx.ASGITransport(app=app)
        async with httpx.AsyncClient(transport=transport, base_url="http://adapter.example.invalid") as client:
            return await client.request(method, path, headers=headers, **kwargs)

    return asyncio.run(run())


def assert_error(response, status, code):
    assert response.status_code == status
    body = response.json()
    assert body.keys() == {"error_code", "message"}
    assert body["error_code"] == code
    assert body["message"]
    assert "Traceback" not in response.text


def test_contract(app, runner):
    schema = app.openapi()
    assert schema == example("openapi")
    assert set(schema["paths"]) == {"/healthz", "/v1/probe", "/v1/session", "/v1/grades", "/v1/schedule"}
    for route in (*RESULTS, "probe"):
        post = schema["paths"][f"/v1/{route}"]["post"]
        assert post["security"] == [{"APIKeyHeader": []}]
        assert set(post["responses"]) == {"200", "401", "403", "422", "429", "501", "502"}
        assert "Retry-After" in post["responses"]["429"]["headers"]
    assert request(app, "/healthz", "GET", {}).json() == example("healthz-response")
    assert request(app, "/openapi.json", "GET").status_code != 200
    runner.assert_not_called()


@pytest.mark.parametrize("route", RESULTS)
def test_examples(app, runner, route):
    runner.return_value = RESULTS[route]
    body = example(f"{route}-request")
    response = request(app, f"/v1/{route}", json=body)
    assert response.status_code == 200
    assert response.headers["cache-control"] == "no-store"
    assert response.json() == example(f"{route}-response")
    operation, payload, timeout = runner.await_args.args
    assert operation == route
    assert payload.model_dump(exclude_none=True) == body
    assert timeout == 15


@pytest.mark.parametrize("token", [None, "", " " * 32, "x" * 31])
def test_startup_token(monkeypatch, token):
    if token is None:
        monkeypatch.delenv("QIANGZHI_ADAPTER_TOKEN")
    else:
        monkeypatch.setenv("QIANGZHI_ADAPTER_TOKEN", token)
    with pytest.raises(RuntimeError):
        create_app()


@pytest.mark.parametrize("timeout", ["0", "-1", "inf", "nan", "invalid"])
def test_bad_timeout(monkeypatch, timeout):
    monkeypatch.setenv("QIANGZHI_TIMEOUT_SECONDS", timeout)
    with pytest.raises((RuntimeError, ValueError)):
        create_app()


@pytest.mark.parametrize("route", RESULTS)
@pytest.mark.parametrize("headers", [{}, {"X-Adapter-Token": "z" * 32}, list(AUTH.items()) * 2])
def test_auth_before_parsing(app, runner, route, headers):
    response = request(app, f"/v1/{route}", headers=headers, content=b"{")
    assert_error(response, 401, "UNAUTHORIZED")
    runner.assert_not_called()


def test_constant_time_comparison(app):
    with patch("adapters.qiangzhi.app.main.hmac.compare_digest", return_value=False) as compare:
        assert_error(request(app, "/v1/session"), 401, "UNAUTHORIZED")
        compare.assert_called_once_with(TOKEN.encode(), TOKEN.encode())


@pytest.mark.parametrize(("route", "change"), [
    ("session", {"username": " "}), ("session", {"password": ""}),
    ("session", {"extra": 1}), ("session", {"school": {}}),
    ("grades", {"year": "2025"}), ("grades", {"year": 0}), ("grades", {"term": True}),
    ("schedule", {"term": 0}), ("schedule", {"term": 4}), ("schedule", {"cookies": ""}),
])
def test_validation(app, runner, route, change):
    body = example(f"{route}-request") | change
    response = request(app, f"/v1/{route}", json=body)
    assert_error(response, 422, "INVALID_REQUEST")
    runner.assert_not_called()


@pytest.mark.parametrize("change", [
    {"port": 0}, {"port": 65536}, {"port": "443"}, {"ssl": 1},
    {"login_variant": "other"}, {"captcha_type": "other"}, {"url_endpoints": {}},
])
def test_school_validation(app, runner, change):
    body = example("session-request")
    body["school"].update(change)
    assert_error(request(app, "/v1/session", json=body), 422, "INVALID_REQUEST")
    runner.assert_not_called()


@pytest.mark.parametrize("prefix", [
    "", "/", "relative", "//host", "/a/", "/a//b", "/./a", "/a/..", "/a/../b",
    "/a%2fb", "/a?x", "/a#x", "/a b", "/中文", "/a/b/c/d/e", "/a\\b", "/a\n", 1,
])
def test_invalid_path_prefix(app, runner, prefix):
    body = example("session-request")
    body["school"]["path_prefix"] = prefix
    assert_error(request(app, "/v1/session", json=body), 422, "INVALID_REQUEST")
    runner.assert_not_called()


@pytest.mark.parametrize("path", [
    "", "relative", "//other.example.invalid", "https://other.example.invalid/", "/a//b", "/a/../b",
    "/./a", "/%2fother", "/a?x", "/a#x", "/a\\b", "/a\n", "/a b",
])
def test_unsafe_login_paths(app, runner, path):
    body = example("session-request")
    body["school"]["login_url_path"] = path
    assert_error(request(app, "/v1/session", json=body), 403, "SCHOOL_NOT_ALLOWED")
    runner.assert_not_called()


@pytest.mark.parametrize("host", [
    "127.0.0.1", "[::1]", "::1", "127.1", "0177.0.0.1", "0x7f000001", "2130706433",
    "a@b.example.invalid", "a/b.example.invalid", "a.example.invalid.", "a.example.invalid:443", "a..example.invalid", "*.example.invalid",
])
def test_reject_even_if_listed(monkeypatch, runner, host):
    monkeypatch.setenv("QIANGZHI_ALLOWED_HOSTS", host)
    body = example("grades-request")
    body["school"]["host"] = host
    assert_error(request(create_app(runner), "/v1/grades", json=body), 403, "SCHOOL_NOT_ALLOWED")
    runner.assert_not_called()


@pytest.mark.parametrize(("allowed", "host", "port", "ok"), [
    ("", HOST, 443, False), (HOST, "sub." + HOST, 443, False),
    (HOST, HOST + ".other.example.invalid", 443, False), (HOST, HOST, 8080, False),
    (HOST, HOST, 80, True), (HOST + ":8443", HOST, 443, False),
    (HOST + ":8443", HOST.upper(), 8443, True),
])
def test_exact_allowlist(monkeypatch, runner, allowed, host, port, ok):
    monkeypatch.setenv("QIANGZHI_ALLOWED_HOSTS", allowed)
    monkeypatch.setenv("QIANGZHI_TIMEOUT_SECONDS", "2.5")
    body = example("schedule-request")
    body["school"].update(host=host, port=port)
    runner.return_value = {"year": 2025, "term": 1, "courses": []}
    response = request(create_app(runner), "/v1/schedule", json=body)
    if ok:
        assert response.json() == {"year": 2025, "term": 1, "courses": []}
        assert runner.await_args.args[-1] == 2.5
    else:
        assert_error(response, 403, "SCHOOL_NOT_ALLOWED")
        runner.assert_not_called()


@pytest.mark.parametrize(("route", "exc", "status", "code"), [
    ("session", AdapterError(Code.INVALID_CREDENTIALS), 401, "INVALID_CREDENTIALS"),
    ("session", AdapterError(Code.CAPTCHA_UNSUPPORTED), 501, "CAPTCHA_UNSUPPORTED"),
    ("grades", AdapterError(Code.SESSION_EXPIRED), 401, "SESSION_EXPIRED"),
    ("schedule", TimeoutError(), 502, "UPSTREAM_UNAVAILABLE"),
    ("grades", AdapterError(Code.UPSTREAM_CHANGED), 502, "UPSTREAM_CHANGED"),
])
def test_failure(app, runner, route, exc, status, code):
    runner.side_effect = exc
    response = request(app, f"/v1/{route}", json=example(f"{route}-request"))
    assert_error(response, status, code)
    if code == "SESSION_EXPIRED":
        assert response.json() == example("error-response")


def test_redaction(app, runner, caplog):
    caplog.set_level(logging.INFO)
    login = example("session-request")
    query = example("grades-request")
    secrets = [login["username"], login["password"], query["cookies"], TOKEN, "PRIVATE_BODY"]
    runner.side_effect = RuntimeError(" ".join(secrets))
    responses = [
        request(app, "/v1/session", json=login),
        request(app, "/v1/grades", json=query),
        request(app, "/v1/session", json=login | {"extra": secrets}),
        request(app, "/v1/grades", headers={**AUTH, "Content-Type": "application/json"},
                content=b'{"cookies":"PRIVATE_BODY"'),
    ]
    assert [r.status_code for r in responses] == [502, 502, 422, 422]
    for value in secrets:
        assert value not in caplog.text + "".join(r.text for r in responses)


def test_deadline_interrupts_call(monkeypatch):
    monkeypatch.setenv("QIANGZHI_TIMEOUT_SECONDS", "0.05")
    stopped = []

    async def stalled(*args):
        try:
            await asyncio.sleep(30)
        finally:
            stopped.append(True)

    response = request(create_app(stalled), "/v1/session", json=example("session-request"))
    assert_error(response, 502, "UPSTREAM_UNAVAILABLE")
    assert stopped == [True]


def test_request_size_limit(app, runner):
    from adapters.qiangzhi.app.main import MAX_REQUEST

    payload = json.dumps(example("session-request")).encode().ljust(MAX_REQUEST)
    headers = {**AUTH, "Content-Type": "application/json"}
    runner.return_value = RESULTS["session"]
    assert request(app, "/v1/session", headers=headers, content=payload).status_code == 200

    async def chunks():
        yield payload
        yield b" "

    for content in (payload + b" ", chunks()):
        assert_error(request(app, "/v1/session", headers=headers, content=content), 422, "INVALID_REQUEST")
    runner.assert_awaited_once()


def test_wrong_content_type(app, runner):
    body = json.dumps(example("session-request"))
    assert_error(request(app, "/v1/session", content=body), 422, "INVALID_REQUEST")
    runner.assert_not_called()


@pytest.mark.parametrize("route", RESULTS)
def test_real_mapping_from_http(route):
    from adapters.qiangzhi.app import worker

    fixture = Path(__file__).parent / "fixtures"
    responses = {
        "session": ["login", "student"], "grades": ["grades"], "schedule": ["classic"],
    }[route]

    def upstream(req):
        name = responses.pop(0)
        headers = [("Set-Cookie", "sid=sample==; Path=/"), ("Set-Cookie", "route=example; Path=/")]
        return httpx.Response(200, text=(fixture / f"{name}.html").read_text(), headers=headers)

    async def run(operation, body, timeout):
        return worker.invoke(operation, body.model_dump(), timeout, httpx.MockTransport(upstream)).model_dump()

    response = request(create_app(run), f"/v1/{route}", json=example(f"{route}-request"))
    assert response.status_code == 200
    assert response.json() == example(f"{route}-response")
    assert not responses


@pytest.mark.parametrize(("host", "port", "ok"), [
    ("jw.example.edu.cn", 80, True), ("jw.example.edu.cn", 443, True),
    ("JW.EXAMPLE.EDU.CN", 8443, True), ("other.example.edu.cn", 8443, False),
    ("jw.example.edu.cn", 8080, False), (HOST, 443, False),
])
def test_probe_policy(monkeypatch, runner, host, port, ok):
    monkeypatch.setenv("QIANGZHI_HOST_POLICY", "edu-cn")
    monkeypatch.setenv("QIANGZHI_EXTRA_PORTS", "jw.example.edu.cn:8443")
    runner.return_value = {"passed": False, "reason": "CAPTCHA"}
    body = {"school": {"host": host, "port": port, "ssl": port != 80}}
    response = request(create_app(runner), "/v1/probe", json=body)
    if ok:
        assert response.json() == {"result": runner.return_value}
        assert runner.await_args.args[0] == "probe"
        assert runner.await_args.args[2] == 8
    else:
        assert_error(response, 403, "SCHOOL_NOT_ALLOWED")
        runner.assert_not_called()


def test_probe_auth_and_school_only(app, runner):
    assert_error(request(app, "/v1/probe", headers={}, content=b"{"), 401, "UNAUTHORIZED")
    for route in RESULTS:
        assert_error(request(app, "/v1/probe", json=example(route + "-request")), 422, "INVALID_REQUEST")
    runner.assert_not_called()


def test_host_concurrency():
    async def exercise():
        ready = asyncio.Event()
        release = asyncio.Event()
        calls = []

        async def run(operation, body, timeout):
            calls.append(operation)
            if len(calls) == 2:
                ready.set()
            await release.wait()
            return {"passed": True, "reason": "OK"}

        transport = httpx.ASGITransport(app=create_app(run))
        async with httpx.AsyncClient(transport=transport, base_url="http://adapter.example.invalid",
                                     headers=AUTH) as client:
            body = {"school": {"host": HOST.upper(), "port": 8443, "ssl": True}}
            tasks = [asyncio.create_task(client.post("/v1/probe", json=body)) for _ in range(2)]
            await asyncio.wait_for(ready.wait(), 2)
            response = await client.post("/v1/session", json=example("session-request"))
            assert_error(response, 429, "RATE_LIMITED")
            assert response.headers["Retry-After"] == "1"
            assert calls == ["probe", "probe"]
            release.set()
            for response in await asyncio.gather(*tasks):
                assert response.status_code == 200
            assert (await client.post("/v1/probe", json=body)).status_code == 200

    asyncio.run(exercise())
