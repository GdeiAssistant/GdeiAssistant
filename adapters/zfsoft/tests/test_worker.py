import asyncio
import json
import sys
from copy import deepcopy
from datetime import datetime, timedelta, timezone
from types import SimpleNamespace
from unittest.mock import MagicMock, Mock
from urllib.parse import urlsplit

import pytest
from school_sdk.client.exceptions import LoginException

from adapters.zfsoft.app import sdk, worker
from adapters.zfsoft.app.errors import AdapterError, Code
from adapters.zfsoft.app.models import Login

SCHOOL = {"host": "campus.example.invalid", "port": 443, "ssl": True}
LOGIN = {"school": SCHOOL, "username": "Student01", "password": "<password>"}
QUERY = {"school": SCHOOL, "cookies": "sid=sample==; route=example", "year": 2025, "term": 3}


@pytest.fixture
def users(monkeypatch, request):
    def new_user(*args, **kwargs):
        user = MagicMock()
        user._http.__enter__.return_value = user._http
        user.get_info.return_value = getattr(request, "param", {"student_number": " Student01 "})
        user.get_cookies.return_value = {"sid": "sample==", "route": "example"}
        user.get_schedule.return_value = {"course_list": []}
        issued.append(user)
        return user

    issued = []
    monkeypatch.setattr(worker, "UserClient", Mock(side_effect=new_user))
    return issued


@pytest.mark.parametrize("options", [
    {}, {"path_prefix": "/jwglxt"}, {"path_prefix": "/A-1/b.c/~d_/jwglxt", "login_url_path": "/custom/login"},
])
def test_all_sdk_endpoints(users, monkeypatch, options):
    original = deepcopy(worker.URL_ENDPOINT)
    school = Mock(wraps=worker.SchoolClient)
    monkeypatch.setattr(worker, "SchoolClient", school)
    worker.invoke("session", LOGIN | {"school": SCHOOL | options}, 3)
    assert "path_prefix" not in school.call_args.kwargs

    def check(defaults, actual, keys=()):
        assert actual.keys() == defaults.keys()
        for key, value in defaults.items():
            path = keys + (key,)
            if isinstance(value, dict):
                check(value, actual[key], path)
            elif path == ("LOGIN", "INDEX") and "login_url_path" in options:
                assert actual[key] == options["login_url_path"]
            elif not value:
                assert actual[key] == ""
            else:
                assert actual[key] == options.get("path_prefix", "") + value

    check(original, school.call_args.kwargs["url_endpoints"])
    assert worker.URL_ENDPOINT == original


def test_login_config_and_cookies(users, monkeypatch):
    school = Mock(wraps=worker.SchoolClient)
    monkeypatch.setattr(worker, "SchoolClient", school)
    original = worker.URL_ENDPOINT["LOGIN"]["INDEX"]
    options = {**SCHOOL, "captcha_type": "captcha", "login_url_path": "/custom/login"}
    expected = {"result": {"cohort_year": None, "cookies": QUERY["cookies"], "canonical_username": "Student01"}}
    assert worker.execute("session", LOGIN | {"school": options}, 3) == expected
    settings = school.call_args.kwargs
    assert settings["timeout"] == 3
    assert settings["retry"] == 1
    assert settings["exist_verify"] is True
    assert settings["url_endpoints"]["LOGIN"]["INDEX"] == "/custom/login"
    assert worker.URL_ENDPOINT["LOGIN"]["INDEX"] == original
    assert worker.UserClient.call_args.kwargs == {
        "account": LOGIN["username"], "password": LOGIN["password"],
    }
    users[0].login.assert_called_once_with()
    users[0].get_info.assert_called_once_with()
    users[0]._http.__exit__.assert_called_once()
    assert worker.execute("session", LOGIN, 15) == expected
    assert school.call_args.kwargs["exist_verify"] is False
    assert users[1] is not users[0]


@pytest.mark.parametrize(("users", "username"), [
    (None, "Student01"), ({}, "Student01"),
    *(({"student_number": value}, "Student01") for value in
      (None, 1234, b"Student01", "  ", "student01", "Student02")),
    *(({"student_number": value}, value) for value in ("ab", "a" * 21, "bad:name")),
], indirect=["users"])
def test_unconfirmed_identity_never_exports_cookies(users, username):
    body = LOGIN | {"username": username}
    assert worker.execute("session", body, 3) == {"error": "INVALID_CREDENTIALS"}
    users[0].login.assert_called_once_with()
    users[0].get_cookies.assert_not_called()


CURRENT = datetime.now(timezone(timedelta(hours=8))).year


@pytest.mark.parametrize(("users", "expected"), [
    ({"student_number": "Student01", "grade": value}, expected)
    for value, expected in [
        (None, None), ("", None), (" 2024 ", 2024), ("2024级", None), ("２０２４", None),
        ("123", None), (2024, None), (str(CURRENT + 1), None), (str(CURRENT), CURRENT),
        (str(CURRENT - 20), CURRENT - 20), (str(CURRENT - 21), None),
    ]
], indirect=["users"])
def test_profile_cohort(users, expected):
    assert worker.execute("session", LOGIN, 3)["result"]["cohort_year"] == expected


def test_identity_comparison_strips_both_sides(users):
    result = worker.execute("session", LOGIN | {"username": " Student01 "}, 3)
    assert result["result"]["canonical_username"] == "Student01"


@pytest.mark.parametrize(("operation", "method", "expected"), [
    ("grades", "get_score_list", []), ("schedule", "get_schedule", {"course_list": []}),
])
def test_cookie_only_query(users, operation, method, expected, monkeypatch):
    score = Mock()
    score.get_score_list.return_value = []
    monkeypatch.setattr(worker, "Score", Mock(return_value=score))
    assert worker.execute(operation, QUERY, 15) == {"result": expected}
    user = users[0]
    user.set_cookies.assert_called_once_with(QUERY["cookies"])
    user.login.assert_not_called()
    user.check_session.assert_not_called()
    getattr(score if operation == "grades" else user, method).assert_called_once_with(year=2025, term=3)
    user._http.__exit__.assert_called_once()


@pytest.mark.parametrize(("operation", "exception", "code"), [
    ("session", LoginException(400, "private"), "INVALID_CREDENTIALS"),
    ("grades", LoginException(400, "private"), "SESSION_EXPIRED"),
    ("schedule", LoginException(400, "private"), "SESSION_EXPIRED"),
    ("session", ImportError("private"), "CAPTCHA_UNSUPPORTED"),
    ("session", TimeoutError("private"), "UPSTREAM_UNAVAILABLE"),
    ("grades", ConnectionError("private"), "UPSTREAM_UNAVAILABLE"),
    ("grades", json.JSONDecodeError("private", '<div id="tips">expired</div>', 0), "SESSION_EXPIRED"),
    ("grades", json.JSONDecodeError("private", "not json", 0), "UPSTREAM_CHANGED"),
    ("schedule", KeyError("private"), "UPSTREAM_CHANGED"),
    ("grades", TypeError("private"), "UPSTREAM_CHANGED"),
    ("session", AdapterError(Code.SCHOOL_NOT_ALLOWED), "SCHOOL_NOT_ALLOWED"),
])
def test_failure_envelope(monkeypatch, operation, exception, code):
    monkeypatch.setattr(worker, "invoke", Mock(side_effect=exception))
    assert worker.execute(operation, {}, 15) == {"error": code}


@pytest.mark.parametrize("target", [
    "https://other.invalid/", "http://campus.example.invalid/",
    "https://campus.example.invalid:8443/", "https://user@campus.example.invalid/",
])
def test_redirect_must_keep_origin(target):
    session = Mock()
    send = session.send
    worker.guard_transport(session, SCHOOL, 3, False)
    assert session.trust_env is False
    with pytest.raises(AdapterError) as error:
        session.send(SimpleNamespace(url=target))
    assert error.value.code == "SCHOOL_NOT_ALLOWED"
    send.assert_not_called()


def test_same_origin_redirect_can_leave_prefix():
    session = Mock()
    send = session.send
    send.return_value.status_code = 200
    worker.guard_transport(session, SCHOOL | {"path_prefix": "/jwglxt"}, 3, False)
    for path in ("/jwglxt/index", "/outside"):
        session.send(SimpleNamespace(url="https://campus.example.invalid" + path))
    assert send.call_count == 2


@pytest.mark.parametrize("login", [True, False])
def test_transport_timeout_and_status(login):
    session = Mock()
    send = session.send
    worker.guard_transport(session, SCHOOL, 3, login)
    request = SimpleNamespace(url="https://campus.example.invalid/index")
    send.return_value.status_code = 200
    session.send(request, timeout=None)
    send.assert_called_once_with(request, timeout=3)
    send.return_value.raise_for_status.assert_called_once()
    send.return_value.status_code = 401
    with pytest.raises(AdapterError) as error:
        session.send(request)
    assert error.value.code == ("INVALID_CREDENTIALS" if login else "SESSION_EXPIRED")


@pytest.mark.parametrize("captcha", ["kap", "kaptcha"])
def test_no_image_solver(users, captcha):
    body = LOGIN | {"school": SCHOOL | {"captcha_type": captcha}}
    assert worker.execute("session", body, 15) == {"error": "CAPTCHA_UNSUPPORTED"}
    assert not users


def test_worker_protocol_without_network():
    body = Login(**(LOGIN | {"school": SCHOOL | {"captcha_type": "kap"}}))
    with pytest.raises(AdapterError) as error:
        asyncio.run(sdk.run_sdk("session", body, 15))
    assert error.value.code == "CAPTCHA_UNSUPPORTED"


def test_worker_timeout_kills_and_reaps(monkeypatch):
    spawn = asyncio.create_subprocess_exec
    children = []

    async def hang(*args, **kwargs):
        for value in (LOGIN["username"], LOGIN["password"]):
            assert value not in str(args)
        assert kwargs["stderr"] == asyncio.subprocess.DEVNULL
        child = await spawn(sys.executable, "-c", "import time; time.sleep(30)", **kwargs)
        children.append(child)
        return child

    monkeypatch.setattr(asyncio, "create_subprocess_exec", hang)
    async def run():
        async with asyncio.timeout(0.2):
            await sdk.run_sdk("session", Login(**LOGIN), 0.2)

    with pytest.raises(TimeoutError):
        asyncio.run(run())
    assert children[0].returncode != 0
    assert children[0].returncode is not None


@pytest.mark.parametrize(("status", "output", "error"), [
    (0, b'{"result": {"cookies":"sid=sample","canonical_username":"Student01"}}', None),
    (0, b'not json', "UPSTREAM_CHANGED"),
    (1, b'', "UPSTREAM_UNAVAILABLE"),
])
def test_process_result(monkeypatch, status, output, error):
    async def spawn(*args, **kwargs):
        async def communicate(payload):
            assert json.loads(payload)["password"] == LOGIN["password"]
            return output, None

        return SimpleNamespace(communicate=communicate, returncode=status)

    monkeypatch.setattr(asyncio, "create_subprocess_exec", spawn)
    call = sdk.run_sdk("session", Login(**LOGIN), 15)
    if error:
        with pytest.raises(AdapterError) as exc:
            asyncio.run(call)
        assert exc.value.code == error
    else:
        assert asyncio.run(call) == {"cookies": "sid=sample", "canonical_username": "Student01"}


def test_sdk_shapes_with_fake_transport(monkeypatch):
    # Exercise the pinned SDK's parsers against synthetic upstream JSON in memory.
    original = worker.UserClient

    def client(*args, **kwargs):
        user = original(*args, **kwargs)
        response = Mock(status_code=200, text="{}")
        response.json.return_value = payload

        def send(request, **kwargs):
            assert urlsplit(request.url).path.startswith("/jwglxt/")
            return response

        user._http.send = send
        return user

    monkeypatch.setattr(worker, "UserClient", client)
    payload = {"items": [{
        "kcmc": "Sample", "kch": "001", "cj": "优秀", "xf": "1.5", "jd": "4",
    }]}
    payload["items"].append({"kcmc": "Sample", "kch": "002"})
    query = QUERY | {"school": SCHOOL | {"path_prefix": "/jwglxt"}}
    grade, repeat = worker.invoke("grades", query, 3)
    assert repeat["course_code"] == "002"
    assert (grade["course_code"], grade["exam_result"], grade["credit"]) == ("001", "优秀", "1.5")
    payload = {"xsxx": {}, "kbList": [{
        "kcmc": "Sample", "zcd": "1-7(单)", "xqj": "2", "jcs": "3-4",
    }]}
    course = worker.invoke("schedule", query, 3)["course_list"][0]
    assert course["place"] == "找不到上课地点"
    assert (course["section"], course["week_day"], course["weeks_arr"]) == ("3-4", "2", [1, 3, 5, 7])


@pytest.mark.parametrize(("html", "reason"), [
    ('<input id="yhm">', "OK"),
    ("<input ID='yhm'><input hidden id=yzm>", "CAPTCHA"),
    ('<div id=yhm></div><!-- zfdun_captcha -->', "CAPTCHA"),
    ('<script>var x = \'<input id="yhm">\';</script>', "NO_FORM"),
    ('<input name="yhm"><div id="YHM"></div>', "NO_FORM"),
    ('<input id="yhm">' + ' ' * (256 * 1024), "INVALID_PAGE"),
])
def test_anonymous_probe(monkeypatch, html, reason):
    import httpx

    upstream = Mock(side_effect=[
        httpx.Response(302, headers={"location": "/login", "set-cookie": "sid=sample; Path=/"}),
        httpx.Response(200, text=html),
    ])
    monkeypatch.setattr("adapters.common.probe.GuardedTransport", lambda: httpx.MockTransport(upstream))
    body = {"school": SCHOOL | {"path_prefix": "/portal"}}
    assert worker.execute("probe", body, 8) == {"result": {"passed": reason == "OK", "reason": reason}}
    first, second = [call.args[0] for call in upstream.call_args_list]
    assert first.url.path == "/portal/xtgl/login_slogin.html"
    assert second.url.path == "/login"
    for request in (first, second):
        assert request.method == "GET" and not request.content
        assert "cookie" not in request.headers and "authorization" not in request.headers


def test_probe_explicit_path_and_origin(monkeypatch):
    import httpx

    upstream = Mock(return_value=httpx.Response(302, headers={"location": "//other.example.invalid/"}))
    monkeypatch.setattr("adapters.common.probe.GuardedTransport", lambda: httpx.MockTransport(upstream))
    body = {"school": SCHOOL | {"path_prefix": "/portal", "login_url_path": "/start"}}
    assert worker.execute("probe", body, 8) == {"error": "SCHOOL_NOT_ALLOWED"}
    upstream.assert_called_once()
    assert upstream.call_args.args[0].url.path == "/start"


@pytest.mark.parametrize("scheme", ["http", "https"])
def test_sdk_session_rechecks_dns_on_redirect(monkeypatch, scheme):
    import socket
    import ssl
    from io import BytesIO

    import requests

    public = "93.184.216.34"
    port = 8443
    lookup = Mock(side_effect=[[(socket.AF_INET, socket.SOCK_STREAM, 6, "", (ip, port))]
                               for ip in (public, "127.0.0.1")])
    sock = Mock()
    sock.getpeername.return_value = (public, port)
    sock.makefile.return_value = BytesIO(
        b"HTTP/1.1 302 Found\r\nLocation: /next\r\nConnection: close\r\nContent-Length: 0\r\n\r\n"
    )
    monkeypatch.setattr(socket, "getaddrinfo", lookup)
    monkeypatch.setattr(socket, "socket", Mock(return_value=sock))
    names = []

    def wrap(context, connected, server_hostname):
        assert context.verify_mode == ssl.CERT_REQUIRED and context.check_hostname
        names.append(server_hostname)
        return connected

    monkeypatch.setattr(ssl.SSLContext, "wrap_socket", wrap)
    with requests.Session() as session:
        worker.guard_transport(session, SCHOOL | {"ssl": scheme == "https", "port": port}, 3, False)
        with pytest.raises(AdapterError) as exc:
            session.get(scheme + "://campus.example.invalid:8443/", verify=False)
    assert exc.value.code == Code.SCHOOL_NOT_ALLOWED
    assert names == ([SCHOOL["host"]] if scheme == "https" else [])
    assert lookup.call_count == 2
    sock.connect.assert_called_once_with((public, port))
    assert b"Host: campus.example.invalid:8443" in sock.sendall.call_args.args[0]


def test_sdk_response_bound(monkeypatch):
    import requests

    response = Mock(headers={})
    response.iter_content.return_value = iter([b"x" * (2 * 1024 * 1024), b"x"])
    monkeypatch.setattr(requests.adapters.HTTPAdapter, "send", Mock(return_value=response))
    with requests.Session() as session:
        worker.guard_transport(session, SCHOOL, 3, False)
        with pytest.raises(AdapterError) as exc:
            session.get("https://campus.example.invalid/")
    assert exc.value.code == Code.UPSTREAM_CHANGED
    response.close.assert_called_once()


def test_sdk_request_budget():
    session = Mock()
    send = session.send
    send.return_value.status_code = 200
    worker.guard_transport(session, SCHOOL, 3, True)
    request = SimpleNamespace(url="https://campus.example.invalid/index")
    for _ in range(18):
        session.send(request)
    with pytest.raises(AdapterError) as exc:
        session.send(request)
    assert exc.value.code == Code.UPSTREAM_UNAVAILABLE
    assert session.max_redirects == 5
    assert send.call_count == 18
