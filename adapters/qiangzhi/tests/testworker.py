import json
from pathlib import Path
from urllib.parse import parse_qs

import httpx
import pytest

from adapters.qiangzhi.app import worker
from adapters.qiangzhi.app.login import interleave
from adapters.qiangzhi.app.schedule import weeks

FIXTURES = Path(__file__).parent / "fixtures"
SCHOOL = {"host": "campus.example.invalid", "port": 443, "ssl": True, "path_prefix": "/portal"}
LOGIN = {"school": SCHOOL, "username": "Stud", "password": "abc"}
QUERY = {"school": SCHOOL, "cookies": "sid=sample==; route=example", "year": 2025, "term": 1}
CHANGED = {"error": "UPSTREAM_CHANGED"}


def page(name):
    return (FIXTURES / f"{name}.html").read_text()


def run(route, body, *responses):
    requests = []

    def respond(request):
        requests.append(request)
        response = responses[len(requests) - 1]
        return response if isinstance(response, httpx.Response) else httpx.Response(200, text=response)

    result = worker.execute(route, body, 3, httpx.MockTransport(respond))
    assert len(requests) == len(responses)
    return result, requests


def session(variant, response):
    body = LOGIN | {"school": SCHOOL | {"login_variant": variant, "login_url_path": "/start"}}
    fixture = "session" if variant == "sess" else "login"
    form = httpx.Response(200, text=page(fixture), headers={"Set-Cookie": "sid=sample; Path=/"})
    key = ["abcdefghi#1200121001"] if variant == "sess" else []
    return run("session", body, form, *key, response)


@pytest.mark.parametrize(("variant", "target", "payload"), [
    ("encoded", "/portal/jsxsd/xk/LoginToXk", "U3R1ZA==%%%YWJj"),
    ("sess", "/portal/Logon.do?method=logon", "Satbcud%d%ef%gabch"),
])
def test_login(variant, target, payload):
    result, requests = session(variant, page("student"))
    assert result == {"result": {"canonical_username": "Stud", "cookies": "sid=sample", "cohort_year": None}}
    assert requests[0].url.path == "/start"
    assert requests[0].method == "GET"
    if variant == "sess":
        assert requests[1].url.raw_path.decode() == target + "&flag=sess"
        assert requests[1].headers["cookie"] == "sid=sample"
    post = requests[-1]
    assert post.url.raw_path.decode() == target
    assert post.method == "POST"
    assert post.headers["cookie"] == "sid=sample"
    assert parse_qs(post.content.decode()) == {"encoded": [payload]}
    assert post.extensions["timeout"]["read"] == 3


def test_interleaving_tail():
    assert interleave("Stud", "a" * 15, "b" * 20 + "#" + "1" * 20) == (
        "Sbtbubdb%b%b%b" + "ab" * 13 + "aa"
    )


@pytest.mark.parametrize("variant", ["encoded", "sess"])
@pytest.mark.parametrize(("response", "error"), [
    (page("rejected"), "INVALID_CREDENTIALS"),
    (page("captcha"), "CAPTCHA_UNSUPPORTED"),
    (page("login"), "UPSTREAM_CHANGED"),
    ("<script>var message='密码错误'</script>未知页面", "UPSTREAM_CHANGED"),
    ("<div>请联系管理员</div>", "UPSTREAM_CHANGED"),
    ("<a href='/portal/jsxsd/framework/xsMain.jsp'>登录</a>", "UPSTREAM_CHANGED"),
])
def test_login_failure(variant, response, error):
    result, _ = session(variant, response)
    assert result == {"error": error}


@pytest.mark.parametrize("variant", ["encoded", "sess"])
def test_preflight_captcha(variant):
    body = LOGIN | {"school": SCHOOL | {"login_variant": variant}}
    result, requests = run("session", body, page("captcha"))
    assert result == {"error": "CAPTCHA_UNSUPPORTED"}
    assert requests[0].url.path == ("/portal/" if variant == "sess" else "/portal/jsxsd/")
    assert requests[0].method == "GET"


@pytest.mark.parametrize("captcha", ["captcha", "kap", "kaptcha"])
def test_configured_captcha(captcha):
    body = LOGIN | {"school": SCHOOL | {"captcha_type": captcha}}
    assert run("session", body)[0] == {"error": "CAPTCHA_UNSUPPORTED"}


@pytest.mark.parametrize("key", ["abcdef", "#1234567890", "a#2222222222", "abc#1", "ab#abc", "x#1#2"])
def test_bad_session_key(key):
    body = LOGIN | {"school": SCHOOL | {"login_variant": "sess"}}
    assert run("session", body, page("session"), key)[0] == CHANGED


def test_no_cookie_no_session():
    assert run("session", LOGIN, page("login"), page("student"))[0] == CHANGED


@pytest.mark.parametrize(("route", "fixture", "path", "field"), [
    ("grades", "grades", "/kscj/cjcx_list", "kksj"),
    ("schedule", "classic", "/xskb/xskb_list.do", "xnxq01id"),
])
def test_contract_data(route, fixture, path, field):
    result, (request,) = run(route, QUERY, page(fixture))
    expected = FIXTURES.parents[1] / "contract" / f"{route}-response.json"
    assert result == {"result": json.loads(expected.read_text())}
    assert request.method == "POST"
    assert request.url.path == "/portal/jsxsd" + path
    assert request.headers["cookie"] == QUERY["cookies"]
    assert parse_qs(request.content.decode())[field] == ["2025-2026-1"]
    assert "encoded" not in request.content.decode()


def test_term_three_and_text_mark():
    html = page("grades").replace("2025-2026-1", "2024-2025-3").replace("优秀", "合格")
    result, (request,) = run("grades", QUERY | {"year": 2024, "term": 3}, html)
    assert parse_qs(request.content.decode())["kksj"] == ["2024-2025-3"]
    row = result["result"]["grades"][0]
    assert (row["score"], row["term"]) == ("合格", 3)


def test_merged_detail():
    result, _ = run("schedule", QUERY, page("detail"))
    first, second, third = result["result"]["courses"]
    assert first == {"name": "示例课甲", "teacher": "教师甲", "location": "教室甲", "weekday": 1,
                     "weeks": [1, 2, 3, 4, 5, 6, 7, 8, 10], "start_section": 1, "section_count": 4}
    assert (second["weekday"], second["location"], second["section_count"]) == (1, None, 3)
    assert second["weeks"] == [12, 14, 16, 18]
    assert (third["weekday"], third["teacher"], third["location"]) == (2, "教师乙", "教室乙")
    assert third["weeks"] == list(range(1, 16, 2))
    assert (third["start_section"], third["section_count"]) == (3, 2)


def test_weekly():
    result, _ = run("schedule", QUERY, page("weekly"))
    sunday, monday, tuesday = result["result"]["courses"]
    assert sunday == {"name": "示例实验", "teacher": "教师甲", "location": "教室甲", "weekday": 7,
                      "weeks": [2, 4, 6], "start_section": 1, "section_count": 2}
    assert monday["weekday"] == 1 and tuesday["weekday"] == 2
    assert monday["weeks"] == [1, 2, 3, 5]
    assert monday["location"] is None and monday["start_section"] == 2


@pytest.mark.parametrize(("text", "expected"), [
    ("1-6周(单)", [1, 3, 5]), ("2-4,8-10双周", [2, 4, 8, 10]),
    ("第1,3,5-8周", [1, 3, 5, 6, 7, 8]), ("3-4周(全部)", [3, 4]),
])
def test_week_ranges(text, expected):
    assert weeks(text) == expected


@pytest.mark.parametrize(("route", "html"), [
    ("schedule", "<table id='kbtable'></table>"),
    ("schedule", page("classic").replace("2025-2026-1", "2025-2026-2")),
    ("schedule", page("classic").replace("2,4(周)", "2,4(?)")),
    ("schedule", page("classic").replace("2,4(周)", "0-2(周)")),
    ("schedule", page("classic").replace("[10节]", "[10-8节]")),
    ("schedule", page("classic").replace("第3-4节", "第3节、第5节").replace("[03-04节]", "")),
    ("schedule", page("classic").replace("第3-4节", "第3节、第5节")),
    ("schedule", page("classic").replace("[03-04节]", "[07-08节]")),
    ("schedule", page("classic").replace("[03-04节]", "[02-03节]")),
    ("schedule", page("detail").replace("3－4节", "5－6节").replace("1-8,10(周)", "1-8,10(周)[1节]")),
    ("schedule", page("classic").replace("Example workshop", "")),
    ("schedule", page("classic").replace("星期日", "星期一")),
    ("schedule", page("classic").replace("colspan=\"6\"", "colspan=\"1000000\"")),
    ("schedule", page("detail").replace("12－18", "18－12")),
    ("schedule", page("detail").replace("教师乙", "教师乙<br>未知字段")),
    ("schedule", page("weekly").replace("时间：", "未知：")),
    ("grades", "<table></table>"),
    ("grades", page("grades").replace("3.7", "NaN")),
    ("grades", page("grades").replace("课程名称", "其它")),
    ("grades", page("grades").replace("88.0", "")),
    ("grades", page("grades").replace("2025-2026-1", "2024-2025-1", 1)),
    ("grades", page("grades").replace("<td>2</td>", "")),
    ("grades", page("grades").replace("</table>", "")),
    ("grades", page("grades") + "<a>下一页</a>"),
    ("grades", page("grades") + '<a rel="next" href="?p=2">›</a>'),
    ("grades", page("grades") + '<a href="/results/2">2</a>'),
    ("grades", page("grades") + '<a href="?pageNo=2">›</a>'),
    ("grades", page("grades") + '<div class="pagination"></div>'),
    ("grades", page("grades") + '<link rel="prev" href="?p=1">'),
    ("grades", page("grades") + "<span>第 1 页，共 2 页</span>"),
    ("grades", page("grades") + "<span>1 / 2</span>"),
    ("grades", page("grades") + "<span>Page 1 of 2</span>"),
    ("grades", page("grades").replace("成绩标识", "最终成绩").replace("88.0</td><td>", "88.0</td><td>92")),
])
def test_no_partial_data(route, html):
    assert run(route, QUERY, html)[0] == CHANGED


@pytest.mark.parametrize("route", ["grades", "schedule"])
def test_no_relogin(route):
    for response in (page("login"), httpx.Response(401)):
        assert run(route, QUERY, response)[0] == {"error": "SESSION_EXPIRED"}


@pytest.mark.parametrize("location", [
    "https://other.example.invalid/", "//other.example.invalid/", "http://campus.example.invalid/",
    "https://campus.example.invalid:8443/", "https://user@campus.example.invalid/",
])
def test_redirect(location):
    redirect = httpx.Response(307, headers={"location": location})
    assert run("session", LOGIN, page("login"), redirect)[0] == {"error": "SCHOOL_NOT_ALLOWED"}


def test_same_origin_redirect():
    redirect = httpx.Response(302, headers={"location": "/outside"})
    result, requests = run("schedule", QUERY, redirect, page("classic"))
    assert "result" in result
    assert requests[1].url.path == "/outside"
    assert requests[1].method == "GET"
    assert requests[1].headers["cookie"] == QUERY["cookies"]


def test_response_limits(monkeypatch):
    size = len(page("grades").encode())
    monkeypatch.setattr(worker, "MAX_RESPONSE", size)
    assert "result" in run("grades", QUERY, page("grades"))[0]
    assert run("grades", QUERY, page("grades") + " ")[0] == CHANGED
    stream = httpx.Response(200, content=iter([page("grades").encode(), b" "]))
    assert run("grades", QUERY, stream)[0] == CHANGED
    compressed = httpx.Response(200, headers={"Content-Encoding": "gzip"}, content=iter([b"x"]))
    assert run("grades", QUERY, compressed)[0] == CHANGED


@pytest.mark.parametrize("variant", ["encoded", "sess"])
def test_session_identity_and_frames(variant):
    for response in (
        page("student") + '<input name="xh" value="Other">',
        page("student").replace("/portal/", "https://other.example.invalid/portal/"),
        httpx.Response(401, text="未能登录"),
        httpx.Response(403, text="请联系管理员"),
        "密码错误次数达到上限",
    ):
        assert session(variant, response)[0] == CHANGED
    assert session(variant, httpx.Response(401, text=page("rejected")))[0] == {"error": "INVALID_CREDENTIALS"}
    html = page("student").replace("xsMain.jsp", "xsMain_new.htmlx")
    assert "result" in session(variant, html)[0]


def test_form_mismatch():
    assert run("session", LOGIN, page("session"))[0] == CHANGED


def test_login_redirect():
    redirect = httpx.Response(302, headers={"location": "/portal/jsxsd/framework/xsMainV.htmlx",
                                            "set-cookie": "sid=example; Path=/"})
    result, calls = run("session", LOGIN, page("login"), redirect, "<a>退出登录</a>")
    assert calls[-1].method == "GET" and not calls[-1].content
    assert result["result"]["cookies"] == "sid=example"


def test_unrecognized_siblings():
    for name, marker in (("classic", "</div>"), ("weekly", "</li>")):
        html = page(name).replace(marker, marker + "<div>未识别课程</div>", 1)
        assert run("schedule", QUERY, html)[0] == CHANGED


def test_oversize_normalized_result(monkeypatch):
    # The repeated week lists expand beyond the original HTML.
    html = page("classic").replace("1-7(单周)", "1-99周").replace("2,4(周)", "1-99周")
    compact = "".join(line.strip() for line in html.splitlines())
    monkeypatch.setattr(worker, "MAX_RESPONSE", len(compact.encode()))
    assert run("schedule", QUERY, compact)[0] == CHANGED


def test_numeric_score_link():
    html = page("grades").replace("88.0", '<a href="/details">88</a>')
    assert run("grades", QUERY, html)[0]["result"]["grades"][1]["score"] == "88"


def test_grade_empty_marker():
    table = '<table id="dataTable"><tr><th>课程名</th><th>成绩</th></tr>'
    html = table + '<tr><td colspan="2">暂无成绩</td></tr></table>'
    assert run("grades", QUERY, html)[0]["result"]["grades"] == []
    assert run("grades", QUERY, html.replace("暂无成绩", "未知"))[0] == CHANGED


def test_encoded_utf8_and_form_escaping():
    body = LOGIN | {"password": "示例"}
    result, requests = run("session", body, page("login"), page("rejected"))
    assert result == {"error": "INVALID_CREDENTIALS"}
    assert requests[-1].content == b"encoded=U3R1ZA%3D%3D%25%25%2556S65L6L"


def test_changed_weekday_header_cannot_hide_course():
    html = page("classic").replace("星期一", "未知")
    assert run("schedule", QUERY, html)[0] == CHANGED


def test_timeout_and_redirect_limit():
    def timeout(req):
        raise httpx.ReadTimeout("example")

    error = {"error": "UPSTREAM_UNAVAILABLE"}
    assert worker.execute("grades", QUERY, 3, httpx.MockTransport(timeout)) == error
    redirects = [httpx.Response(302, headers={"location": "/again"}) for _ in range(6)]
    assert run("grades", QUERY, *redirects)[0] == error


def test_hidden_title_must_match():
    html = page("detail").replace("示例课甲", "另一门课程", 1)
    assert run("schedule", QUERY, html)[0] == CHANGED


def test_duplicate_and_distinct_details():
    html = page("classic")
    detail = html[html.index('<div class="kbcontent">'):html.index("</div>") + 6]
    duplicate = html.replace(detail, detail * 2)
    assert run("schedule", QUERY, duplicate)[0] == run("schedule", QUERY, html)[0]
    distinct = duplicate.replace("Example seminar", "Other seminar", 1)
    result, _ = run("schedule", QUERY, distinct)
    assert len(result["result"]["courses"]) == 3


@pytest.mark.parametrize(("options", "html", "reason", "path"), [
    ({}, page("login"), "OK", "/portal/jsxsd/"),
    ({"login_variant": "sess"}, page("session"), "OK", "/portal/"),
    ({"login_url_path": "/start"}, '<form id="loginForm">', "OK", "/start"),
    ({}, '<input id="userPassword">', "OK", "/portal/jsxsd/"),
    ({}, page("captcha"), "CAPTCHA", "/portal/jsxsd/"),
    ({}, page("student"), "NO_FORM", "/portal/jsxsd/"),
])
def test_probe(options, html, reason, path):
    result, (request,) = run("probe", {"school": SCHOOL | options}, html)
    assert result == {"result": {"passed": reason == "OK", "reason": reason}}
    assert request.url.path == path
    assert request.method == "GET" and not request.content
    assert request.extensions["timeout"]["read"] == 3
    assert request.extensions["timeout"]["connect"] == 2


@pytest.mark.parametrize("target", [
    "//other.example.invalid/", "http://campus.example.invalid/", "https://campus.example.invalid:8443/",
    "https://user@campus.example.invalid/",
])
def test_probe_redirect_origin(target):
    redirect = httpx.Response(302, headers={"location": target})
    result, _ = run("probe", {"school": SCHOOL}, redirect)
    assert result == {"error": "SCHOOL_NOT_ALLOWED"}


def test_probe_no_cookies_or_third_redirect():
    body = {"school": SCHOOL}

    def redirect():
        return httpx.Response(302, headers={"location": "/again", "set-cookie": "sid=sample; Path=/"})

    result, requests = run("probe", body, redirect(), redirect(), page("login"))
    assert result == {"result": {"passed": True, "reason": "OK"}}
    assert all("cookie" not in request.headers for request in requests)
    assert requests[-1].url.path == "/again"
    result, _ = run("probe", body, redirect(), redirect(), redirect())
    assert result == {"result": {"passed": False, "reason": "REDIRECT_LIMIT"}}


def test_probe_limit_and_status():
    body = {"school": SCHOOL}
    data = page("login").encode().ljust(256 * 1024)
    assert run("probe", body, httpx.Response(200, content=data))[0]["result"]["passed"]
    for response in (httpx.Response(200, content=iter([data, b"x"])),
                     httpx.Response(200, headers={"Content-Length": str(len(data) + 1)}),
                     httpx.Response(200, headers={"Content-Encoding": "gzip"}, content=iter([data]))):
        assert run("probe", body, response)[0]["result"] == {"passed": False, "reason": "INVALID_PAGE"}
    result, _ = run("probe", body, httpx.Response(201, text=page("login")))
    assert result == {"result": {"passed": False, "reason": "HTTP_STATUS"}}
