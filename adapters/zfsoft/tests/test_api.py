import asyncio
import hashlib
import json
import logging
from pathlib import Path
from unittest.mock import AsyncMock, Mock, patch

import httpx
import pytest

from adapters.zfsoft.app.errors import AdapterError, Code
from adapters.zfsoft.app.main import create_app

CONTRACT = Path(__file__).parents[1] / "contract"
TOKEN = "x" * 32
AUTH = {"X-Adapter-Token": TOKEN}
HOST = "campus.example.invalid"


def example(name):
    return json.loads((CONTRACT / f"{name}.json").read_text())


# school_sdk/client/api/score.py Score._parse and schedule_parse.py ScheduleParse._parse
RESULTS = {
    "session": {"cohort_year": 2024, "canonical_username": "Student01", "cookies": "sid=sample==; route=example"},
    "grades": [
        {
            "course_name": "Example seminar", "course_code": "0001",
            "course_nature": "Elective", "exam_result": "优秀", "exam_score": "95",
            "credit": "2.5", "grade_point": None, "grade": "2024",
        },
        {
            "course_name": "Example seminar", "course_code": None,
            "course_nature": None, "exam_result": "88.0", "credit": "",
            "grade_point": "3.7",
        },
    ],
    "schedule": {
        "class_name": "Example class", "username": "Private student",
        "course_list": [
            {"course": "Example seminar", "place": "Room A", "teacher": "Example teacher",
             "week_day": "1", "section": "3-4", "weeks_arr": [1, 3, 5, 7],
             "time": {"start": [10, 25], "last": [11, 15]}, "weeks_text": "1-7(单)"},
            {"course": "Example workshop", "place": "找不到上课地点", "teacher": None,
             "week_day": "7", "section": "10", "weeks_arr": [2, 4]},
        ],
    },
}


@pytest.fixture(autouse=True)
def settings(monkeypatch):
    monkeypatch.setenv("ZFSOFT_ADAPTER_TOKEN", TOKEN)
    monkeypatch.setenv("ZFSOFT_ALLOWED_HOSTS", f" {HOST.upper()}, {HOST}:8443 ")
    monkeypatch.delenv("ZFSOFT_TIMEOUT_SECONDS", raising=False)


@pytest.fixture
def sdk():
    return AsyncMock()


@pytest.fixture
def app(sdk):
    return create_app(sdk)


def request(app, path, method="POST", headers=AUTH, **kwargs):
    async def run():
        transport = httpx.ASGITransport(app=app)
        async with httpx.AsyncClient(transport=transport, base_url="http://adapter.invalid") as client:
            return await client.request(method, path, headers=headers, **kwargs)

    return asyncio.run(run())


def assert_error(response, status, code):
    assert response.status_code == status
    body = response.json()
    assert body.keys() == {"error_code", "message"}
    assert body["error_code"] == code
    assert body["message"]
    assert "Traceback" not in response.text


def test_contract(app, sdk):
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
    sdk.assert_not_called()


@pytest.mark.parametrize("route", RESULTS)
def test_examples(app, sdk, route):
    sdk.return_value = RESULTS[route]
    body = example(f"{route}-request")
    response = request(app, f"/v1/{route}", json=body)
    assert response.status_code == 200
    assert response.headers["cache-control"] == "no-store"
    assert response.json() == example(f"{route}-response")
    operation, payload, timeout = sdk.await_args.args
    assert operation == route
    assert payload.model_dump(exclude_none=True) == body
    assert timeout == 15


@pytest.mark.parametrize("token", [None, "", " " * 32, "x" * 31])
def test_startup_token(monkeypatch, token):
    if token is None:
        monkeypatch.delenv("ZFSOFT_ADAPTER_TOKEN")
    else:
        monkeypatch.setenv("ZFSOFT_ADAPTER_TOKEN", token)
    with pytest.raises(RuntimeError):
        create_app()


@pytest.mark.parametrize("timeout", ["0", "-1", "inf", "nan", "invalid"])
def test_bad_timeout(monkeypatch, timeout):
    monkeypatch.setenv("ZFSOFT_TIMEOUT_SECONDS", timeout)
    with pytest.raises((RuntimeError, ValueError)):
        create_app()


@pytest.mark.parametrize("route", RESULTS)
@pytest.mark.parametrize("headers", [{}, {"X-Adapter-Token": "z" * 32}, list(AUTH.items()) * 2])
def test_auth_before_parsing(app, sdk, route, headers):
    response = request(app, f"/v1/{route}", headers=headers, content=b"{")
    assert_error(response, 401, "UNAUTHORIZED")
    sdk.assert_not_called()


def test_constant_time_comparison(app):
    with patch("adapters.zfsoft.app.main.hmac.compare_digest", return_value=False) as compare:
        assert_error(request(app, "/v1/session"), 401, "UNAUTHORIZED")
        compare.assert_called_once_with(TOKEN.encode(), TOKEN.encode())


@pytest.mark.parametrize(("route", "change"), [
    ("session", {"username": " "}), ("session", {"password": ""}),
    ("session", {"extra": 1}), ("session", {"school": {}}),
    ("grades", {"year": "2025"}), ("grades", {"year": 0}), ("grades", {"term": True}),
    ("schedule", {"term": 0}), ("schedule", {"term": 4}), ("schedule", {"cookies": ""}),
])
def test_validation(app, sdk, route, change):
    body = example(f"{route}-request") | change
    response = request(app, f"/v1/{route}", json=body)
    assert_error(response, 422, "INVALID_REQUEST")
    sdk.assert_not_called()


@pytest.mark.parametrize("change", [
    {"port": 0}, {"port": 65536}, {"port": "443"}, {"ssl": 1},
    {"captcha_type": "other"}, {"url_endpoints": {}},
])
def test_school_validation(app, sdk, change):
    body = example("session-request")
    body["school"].update(change)
    assert_error(request(app, "/v1/session", json=body), 422, "INVALID_REQUEST")
    sdk.assert_not_called()


@pytest.mark.parametrize("prefix", [
    "", "/", "relative", "//host", "/a/", "/a//b", "/./a", "/a/..", "/a/../b",
    "/a%2fb", "/a?x", "/a#x", "/a b", "/中文", "/a/b/c/d/e", "/a\\b", "/a\n", 1,
])
def test_invalid_path_prefix(app, sdk, prefix):
    body = example("session-request")
    body["school"]["path_prefix"] = prefix
    assert_error(request(app, "/v1/session", json=body), 422, "INVALID_REQUEST")
    sdk.assert_not_called()


@pytest.mark.parametrize("path", [
    "", "relative", "//other.invalid", "https://other.invalid/", "/a//b", "/a/../b",
    "/./a", "/%2fother", "/a?x", "/a#x", "/a\\b", "/a\n", "/a b",
])
def test_unsafe_login_paths(app, sdk, path):
    body = example("session-request")
    body["school"]["login_url_path"] = path
    assert_error(request(app, "/v1/session", json=body), 403, "SCHOOL_NOT_ALLOWED")
    sdk.assert_not_called()


@pytest.mark.parametrize("host", [
    "127.0.0.1", "[::1]", "::1", "127.1", "0177.0.0.1", "0x7f000001", "2130706433",
    "a@b.invalid", "a/b.invalid", "a.invalid.", "a.invalid:443", "a..invalid", "*.invalid",
])
def test_reject_even_if_listed(monkeypatch, sdk, host):
    monkeypatch.setenv("ZFSOFT_ALLOWED_HOSTS", host)
    body = example("grades-request")
    body["school"]["host"] = host
    assert_error(request(create_app(sdk), "/v1/grades", json=body), 403, "SCHOOL_NOT_ALLOWED")
    sdk.assert_not_called()


@pytest.mark.parametrize(("allowed", "host", "port", "ok"), [
    ("", HOST, 443, False), (HOST, "sub." + HOST, 443, False),
    (HOST, HOST + ".other.invalid", 443, False), (HOST, HOST, 8080, False),
    (HOST, HOST, 80, True), (HOST + ":8443", HOST, 443, False),
    (HOST + ":8443", HOST.upper(), 8443, True),
])
def test_exact_allowlist(monkeypatch, sdk, allowed, host, port, ok):
    monkeypatch.setenv("ZFSOFT_ALLOWED_HOSTS", allowed)
    monkeypatch.setenv("ZFSOFT_TIMEOUT_SECONDS", "2.5")
    body = example("schedule-request")
    body["school"].update(host=host, port=port)
    sdk.return_value = {"course_list": []}
    response = request(create_app(sdk), "/v1/schedule", json=body)
    if ok:
        assert response.json() == {"year": 2025, "term": 1, "courses": []}
        assert sdk.await_args.args[-1] == 2.5
    else:
        assert_error(response, 403, "SCHOOL_NOT_ALLOWED")
        sdk.assert_not_called()


@pytest.mark.parametrize(("route", "exc", "status", "code"), [
    ("session", AdapterError(Code.INVALID_CREDENTIALS), 401, "INVALID_CREDENTIALS"),
    ("session", AdapterError(Code.CAPTCHA_UNSUPPORTED), 501, "CAPTCHA_UNSUPPORTED"),
    ("grades", AdapterError(Code.SESSION_EXPIRED), 401, "SESSION_EXPIRED"),
    ("schedule", TimeoutError(), 502, "UPSTREAM_UNAVAILABLE"),
    ("grades", AdapterError(Code.UPSTREAM_CHANGED), 502, "UPSTREAM_CHANGED"),
])
def test_failure(app, sdk, route, exc, status, code):
    sdk.side_effect = exc
    response = request(app, f"/v1/{route}", json=example(f"{route}-request"))
    assert_error(response, status, code)
    if code == "SESSION_EXPIRED":
        assert response.json() == example("error-response")


@pytest.mark.parametrize("number", [" Student01 ", "student01", "", "Student02"])
def test_session_reads_authenticated_profile(monkeypatch, number):
    from adapters.zfsoft.app import worker

    original = worker.UserClient
    profile = f"""<form id="ajaxForm"><div><div class="panel-heading">
        <div><div><div><div><p>{number}</p></div></div></div></div></div></div></form>"""

    def client(*args, **kwargs):
        user = original(*args, **kwargs)
        user.login = lambda: user._http.cookies.set("sid", "sample")
        user._http.send = Mock(return_value=Mock(status_code=200, content=profile.encode()))
        return user

    monkeypatch.setattr(worker, "UserClient", client)

    async def invoke(operation, body, timeout):
        return worker.invoke(operation, body.model_dump(exclude_none=True), timeout)

    response = request(create_app(invoke), "/v1/session", json=example("session-request"))
    if number.strip() == "Student01":
        assert response.json() == {"cookies": "sid=sample", "canonical_username": "Student01", "cohort_year": None}
    else:
        assert_error(response, 401, "INVALID_CREDENTIALS")
        assert "sid=sample" not in response.text


def test_redaction(app, sdk, caplog):
    caplog.set_level(logging.INFO)
    login = example("session-request")
    query = example("grades-request")
    secrets = [login["username"], login["password"], query["cookies"], TOKEN, "PRIVATE_BODY"]
    sdk.side_effect = RuntimeError(" ".join(secrets))
    responses = [
        request(app, "/v1/session", json=login),
        request(app, "/v1/grades", json=query),
        request(app, "/v1/session", json=login | {"extra": secrets}),
        request(app, "/v1/grades", headers={**AUTH, "Content-Type": "application/json"},
                content=b'{"cookies":"PRIVATE_BODY"'),
    ]
    assert [r.status_code for r in responses] == [502, 502, 422, 422]
    digest = hashlib.sha256(login["username"].encode()).hexdigest()[:12]
    assert digest not in caplog.text
    for value in secrets:
        assert value not in caplog.text + "".join(r.text for r in responses)


@pytest.mark.parametrize(("route", "raw"), [
    ("session", ""), ("session", {}), ("grades", {}), ("grades", [{}]),
    ("grades", [{"course_code": "a", "credit": "NaN"}]),
    ("grades", [{"course_name": "a", "grade_point": True}]),
    ("grades", [{"exam_result": []}]),
    ("schedule", {}), ("schedule", {"course_list": {}}),
    *[("schedule", {"course_list": [row]}) for row in [
        {}, None, {"week_day": "8"}, {"week_day": 0}, {"section": "2-1"},
        {"section": "0"}, {"section": "1,3"}, {"section": "2", "weeks_arr": [True]},
    ]],
])
def test_unmappable(app, sdk, route, raw):
    sdk.return_value = raw
    response = request(app, f"/v1/{route}", json=example(f"{route}-request"))
    assert_error(response, 502, "UPSTREAM_CHANGED")


def test_absent_fields_and_numeric_score(app, sdk):
    sdk.return_value = [{"exam_result": 0, "credit": 0}]
    result = request(app, "/v1/grades", json=example("grades-request")).json()
    assert result["grades"] == [{
        "course_id": None, "course_name": None, "course_type": None,
        "credit": 0, "score": "0", "grade_point": None, "term": 1,
    }]
    sdk.return_value = {"course_list": [{"course": "找不到课程名"}]}
    result = request(app, "/v1/schedule", json=example("schedule-request")).json()
    assert all(value is None for value in result["courses"][0].values())


def test_deadline_interrupts_call(monkeypatch):
    monkeypatch.setenv("ZFSOFT_TIMEOUT_SECONDS", "0.05")
    stopped = []

    async def stalled(*args):
        try:
            await asyncio.sleep(30)
        finally:
            stopped.append(True)

    response = request(create_app(stalled), "/v1/session", json=example("session-request"))
    assert_error(response, 502, "UPSTREAM_UNAVAILABLE")
    assert stopped == [True]


def test_probe_auth_and_school_only(app, sdk):
    body = {"school": example("session-request")["school"]}
    assert_error(request(app, "/v1/probe", headers={}, content=b"{"), 401, "UNAUTHORIZED")
    for extra in ({"username": "Stud"}, {"password": "sample"}, {"cookies": "sid=sample"}):
        assert_error(request(app, "/v1/probe", json=body | extra), 422, "INVALID_REQUEST")
    sdk.assert_not_called()
    sdk.return_value = {"passed": True, "reason": "OK"}
    assert request(app, "/v1/probe", json=body).json() == {"result": sdk.return_value}
    operation, payload, timeout = sdk.await_args.args
    assert (operation, timeout) == ("probe", 8)
    assert payload.model_dump(exclude_none=True) == body
    sdk.return_value = {"passed": False, "reason": "<private>"}
    response = request(app, "/v1/probe", json=body)
    assert_error(response, 502, "UPSTREAM_CHANGED")
    assert "<private>" not in response.text


def test_host_window_covers_all_operations(monkeypatch, sdk):
    host = "jw.example.edu.cn"
    monkeypatch.setenv("ZFSOFT_HOST_POLICY", "edu-cn")
    monkeypatch.setenv("ZFSOFT_EXTRA_PORTS", host + ":8443")
    app = create_app(sdk)
    sdk.return_value = {"passed": True, "reason": "OK"}
    school = {"host": host.upper(), "port": 8443, "ssl": True}
    for _ in range(12):
        assert request(app, "/v1/probe", json={"school": school}).status_code == 200
    for route in RESULTS:
        body = example(route + "-request")
        body["school"].update(host=host, port=80, ssl=False)
        response = request(app, "/v1/" + route, json=body)
        assert_error(response, 429, "RATE_LIMITED")
        assert 1 <= int(response.headers["Retry-After"]) <= 60
    assert sdk.await_count == 12
    school.update(host="other.example.edu.cn", port=443)
    assert request(app, "/v1/probe", json={"school": school}).status_code == 200
