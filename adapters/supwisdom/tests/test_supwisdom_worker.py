import hashlib
import json

import httpx
import pytest

from adapters.supwisdom.app import page, worker

SCHOOL = {"host": "campus.example.invalid", "port": 443, "ssl": True}
LOGIN = {"school": SCHOOL, "username": " Student01 ", "password": "synthetic"}
QUERY = {"school": SCHOOL, "cookies": "SESSION=sample==; route=example", "year": 2025, "term": 1}
SALT = "00000000-0000-4000-8000-000000000000"
FORM = "<script>window.NEED_CAPTCHA = null; baseUrl: '/student/static/authc-local'</script>"
OPTIONS = ('<select id="allSemesters"><option value="all">全部学期</option><option value="42" selected>2025-2026-1</option>'
           '<option value="41">2024-2025学年第二学期</option></select>')
TABLE = OPTIONS + "<script>var dataId = 77;</script>"
PERSON = OPTIONS + "<script>data['stdPersonId'] = 88; bizTypeId: 3</script>"
CHANGED = {"error": "UPSTREAM_CHANGED"}


def reply(data, **kwargs):
    return httpx.Response(200, json=data, **kwargs)


def moved(target):
    return httpx.Response(302, headers={"Location": target})


def run(route, body, *responses):
    requests = []

    def respond(request):
        requests.append(request)
        response = responses[len(requests) - 1]
        return response if isinstance(response, httpx.Response) else httpx.Response(200, text=response)

    result = worker.execute(route, body, 3, httpx.MockTransport(respond))
    assert len(requests) == len(responses)
    return result, [request.url.raw_path.decode() for request in requests], requests


def signin(answer, *after, form=FORM, school=SCHOOL):
    first = httpx.Response(200, text=form, headers={"Set-Cookie": "SESSION=sample; Path=/"})
    return run("session", LOGIN | {"school": school}, first, SALT, reply(answer), *after)


@pytest.mark.parametrize("root", [None, "/integration"])
def test_login(root):
    school = SCHOOL | ({"path_prefix": root} if root else {})
    result, paths, requests = signin({"result": True}, TABLE, school=school)
    root = root or "/student"
    assert result == {"result": {"canonical_username": "Student01", "cookies": "SESSION=sample", "cohort_year": None}}
    assert paths == [root + "/login", root + "/login-salt", root + "/login", root + "/for-std/course-table"]
    assert requests[2].headers["cookie"] == "SESSION=sample"
    assert json.loads(requests[2].content) == {
        "username": "Student01", "captcha": "",
        "password": hashlib.sha1(f"{SALT}-synthetic".encode()).hexdigest()}


@pytest.mark.parametrize(("answer", "code"), [
    ({"result": False, "message": "用户名或密码错误"}, "INVALID_CREDENTIALS"),
    ({"result": False, "message": None, "needCaptcha": True}, "INVALID_CREDENTIALS"),
    ({"result": False, "message": "验证码错误"}, "CAPTCHA_UNSUPPORTED"),
    ({"result": "true"}, "UPSTREAM_CHANGED"), ({}, "UPSTREAM_CHANGED"), ([], "UPSTREAM_CHANGED"),
])
def test_rejected_login(answer, code):
    assert signin(answer)[0] == {"error": code}


@pytest.mark.parametrize(("after", "code"), [
    (["<p>staff</p>"], "UPSTREAM_CHANGED"),
    ([moved("/student/login"), FORM], "UPSTREAM_CHANGED"),
    ([moved("https://cas.example.invalid/")], "SCHOOL_NOT_ALLOWED"),
])
def test_login_needs_the_student_page(after, code):
    assert signin({"result": True}, *after)[0] == {"error": code}


@pytest.mark.parametrize(("html", "code"), [
    (FORM.replace("null", "true"), "CAPTCHA_UNSUPPORTED"), ("<form></form>", "UPSTREAM_CHANGED"),
])
def test_unusable_form_sends_no_password(html, code):
    assert run("session", LOGIN, html)[0] == {"error": code}


def test_refusals_before_any_request():
    captcha = LOGIN | {"school": SCHOOL | {"captcha_type": "captcha"}}
    assert run("session", captcha)[0] == {"error": "CAPTCHA_UNSUPPORTED"}
    assert run("session", LOGIN | {"username": "a@b.invalid"})[0] == {"error": "INVALID_REQUEST"}
    assert run("grades", QUERY | {"cookies": "broken"})[0] == {"error": "INVALID_REQUEST"}
    assert run("session", LOGIN, FORM, "<html>")[0] == CHANGED


@pytest.mark.parametrize(("html", "reason"), [
    (FORM, "OK"), (FORM.replace("null", "'true'"), "CAPTCHA"), ("NEED_CAPTCHA = null", "NO_FORM"), ("", "NO_FORM"),
])
def test_probe(html, reason):
    result, paths, _ = run("probe", {"school": SCHOOL}, html)
    assert result == {"result": {"passed": reason == "OK", "reason": reason}}
    assert paths == ["/student/login"]
    assert run("probe", {"school": SCHOOL | {"path_prefix": "/eams5"}}, html)[1] == ["/eams5/login"]


@pytest.mark.parametrize("route", ["grades", "schedule"])
@pytest.mark.parametrize("response", [
    httpx.Response(401), moved("https://cas.example.invalid/login"), moved("http://campus.example.invalid/student/login"),
])
def test_expired(route, response):
    assert run(route, QUERY, response)[0] == {"error": "SESSION_EXPIRED"}
    assert run(route, QUERY, moved("/student/login"), FORM)[0] == {"error": "SESSION_EXPIRED"}


GRADE = {"course": {"code": "C1", "nameZh": "高等 数学", "credits": 4}, "gaGrade": "优秀", "gp": "4.0",
         "published": True, "courseType": {"nameZh": "必修"}}


def test_grades():
    listed = [GRADE, GRADE | {"published": False}, GRADE | {"gaGrade": "--"},
              {"course": None, "lessonNameZh": "实验", "gaGrade": 88.5, "gp": None}]
    result, paths, requests = run("grades", QUERY, moved("/student/for-std/grade/sheet/semester-index/77"), OPTIONS,
                                  reply({"semesterId2studentGrades": {"42": listed}}))
    assert paths[-1] == "/student/for-std/grade/sheet/info/77?semester=42"
    assert requests[0].headers["cookie"] == "SESSION=sample==; route=example"
    assert result["result"] == {"year": 2025, "term": 1, "grades": [
        {"course_id": "C1", "course_name": "高等 数学", "credit": 4.0, "score": "优秀", "grade_point": 4.0,
         "course_type": "必修", "term": 1},
        {"course_id": None, "course_name": "实验", "credit": None, "score": "88.5", "grade_point": None,
         "course_type": None, "term": 1}]}


def test_grades_id_from_page_and_empty_term():
    html = OPTIONS + '<input type="hidden" id="studentId" value="99">'
    result, paths, _ = run("grades", QUERY, html, reply({"semesterId2studentGrades": {}}))
    assert result["result"]["grades"] == [] and paths[-1].startswith("/student/for-std/grade/sheet/info/99?")


@pytest.mark.parametrize("data", [
    {}, {"semesterId2studentGrades": []}, {"semesterId2studentGrades": {"41": [GRADE]}},
    {"semesterId2studentGrades": {"42": [GRADE | {"course": {}}]}}, {"semesterId2studentGrades": {"42": ["x"]}},
])
def test_changed_grades(data):
    assert run("grades", QUERY, TABLE, reply(data))[0] == CHANGED


ACTIVITY = {"courseName": "物理", "teachers": ["王老师(1001)", "李老师"], "campus": "主校区", "room": "A(101)",
            "weekday": 2, "startUnit": 3, "endUnit": 4, "weekIndexes": [3, 1, 1]}
PHYSICS = {"name": "物理", "teacher": "李老师、王老师", "location": "主校区 A(101)", "weekday": 2,
           "start_section": 3, "section_count": 2, "weeks": [1, 3]}


@pytest.mark.parametrize("wrap", [lambda t: {"studentTableVms": [t]}, lambda t: {"studentTableVm": t}])
def test_printed_schedule(wrap):
    result, paths, _ = run("schedule", QUERY, TABLE, reply(wrap({"activities": [ACTIVITY]})))
    assert result["result"] == {"year": 2025, "term": 1, "courses": [PHYSICS]}
    assert paths[-1] == "/student/for-std/course-table/semester/42/print-data?semesterId=42&hasExperiment=true"


def test_printed_schedule_with_student_id():
    result, paths, _ = run("schedule", QUERY, TABLE, httpx.Response(404),
                           reply({"studentTableVms": [{"activities": [ACTIVITY]}, {"activities": []}]}))
    assert result["result"]["courses"] == [PHYSICS]
    assert "/print-data/77?" in paths[-1]


@pytest.mark.parametrize("change", [
    {"weekday": 8}, {"startUnit": 5}, {"endUnit": None}, {"weekIndexes": []}, {"weekIndexes": ["1"]}, {"courseName": " "},
])
def test_changed_printed_schedule(change):
    body = {"studentTableVms": [{"activities": [ACTIVITY | change]}]}
    assert run("schedule", QUERY, TABLE, reply(body))[0] == CHANGED


INDEX = {"lessonIds": [1, 2], "lessonId2Flag": {"1": "publish", "2": "draft"}, "timeTableLayoutId": 5}
UNITS = {"result": {"courseUnitList": [{"indexNo": 1, "startTime": 800, "endTime": 845},
                                       {"indexNo": 2, "startTime": 850, "endTime": 935}]}}
ENTRY = {"lessonId": 1, "weekday": 1, "startTime": "08:00", "endTime": 935, "weekIndex": 1, "personName": "王老师",
         "room": {"nameZh": "B202"}}


def datum(*entries, **lesson):
    return reply({"result": {"lessonList": [{"id": 1, "courseName": "化学"} | lesson], "scheduleList": entries}})


def test_scheduled():
    entries = [ENTRY, ENTRY | {"personName": "李老师"}, ENTRY | {"weekIndex": 2},
               ENTRY | {"weekIndex": 2, "personName": "李老师"}]
    result, paths, requests = run("schedule", QUERY, PERSON, reply(INDEX), reply(UNITS), datum(*entries))
    assert result["result"]["courses"] == [{"name": "化学", "teacher": "李老师、王老师", "location": "B202",
                                            "weekday": 1, "start_section": 1, "section_count": 2, "weeks": [1, 2]}]
    assert paths[1] == "/student/for-std/course-table/get-data?bizTypeId=3&semesterId=42"
    assert json.loads(requests[2].content) == {"timeTableLayoutId": 5}
    assert json.loads(requests[3].content) == {"lessonIds": [1], "studentId": None, "stdPersonId": 88, "weekIndex": None}


def test_scheduled_fallbacks():
    entry = ENTRY | {"personName": None, "room": None, "customPlace": "操场"}
    result, *_ = run("schedule", QUERY, PERSON, reply(INDEX), reply(UNITS),
                     datum(entry, teacherAssignmentList=[{"name": "赵老师"}]))
    course, = result["result"]["courses"]
    assert (course["teacher"], course["location"]) == ("赵老师", "操场")
    assert run("schedule", QUERY, PERSON, reply(INDEX | {"lessonIds": [2]}))[0]["result"]["courses"] == []


@pytest.mark.parametrize("change", [{"startTime": 1000, "endTime": 1100}, {"startTime": None}, {"lessonId": 9}, {"weekday": 0}])
def test_changed_scheduled(change):
    assert run("schedule", QUERY, PERSON, reply(INDEX), reply(UNITS), datum(ENTRY | change))[0] == CHANGED


@pytest.mark.parametrize("route", ["grades", "schedule"])
def test_unknown_term(route):
    result, *_ = run(route, QUERY | {"year": 2020}, TABLE)
    assert result["result"]["grades" if route == "grades" else "courses"] == []
    assert run(route, QUERY | {"year": 2020}, OPTIONS.replace("2024-2025学年第二学期", "学期甲"))[0] == CHANGED


@pytest.mark.parametrize(("label", "expected"), [
    ("2025-2026-1", (2025, 1)), ("2025-2026学年第二学期", (2025, 2)), ("2025-2026 春季学期", (2025, 2)),
    ("2025-2026学年 3", (2025, 3)), ("2025-2027-1", None), ("2025-2026-4", None), ("2025秋", None),
])
def test_period(label, expected):
    assert page.period(label) == expected


def test_ambiguous_student_id():
    html = OPTIONS + "<script>var studentId = 1;</script><script>var studentId = 2;</script>"
    assert run("grades", QUERY, html)[0] == CHANGED


def test_failures():
    assert run("grades", QUERY, httpx.Response(500))[0] == {"error": "UPSTREAM_UNAVAILABLE"}
    assert run("grades", QUERY, *[moved("/student/x")] * 6)[0] == {"error": "UPSTREAM_UNAVAILABLE"}
