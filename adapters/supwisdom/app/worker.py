"""One isolated request. Only the result envelope goes to stdout."""

import hashlib
import json
import logging
import re
import sys
from contextlib import redirect_stdout

import httpx

from adapters.common.errors import AdapterError, Code
from adapters.common.models import Grades, Login, Probe, Query, Schedule, Session
from adapters.common.network import GuardedTransport, read_page
from adapters.common.probe import probe

from . import page, records


MAX_RESPONSE = 2 * 1024 * 1024
MISSING = (400, 404, 405, 422)


class Site:
    """Same-origin requests below the application's context path."""

    def __init__(self, client, school, signing_in):
        self.client = client
        self.origin = f"{'https' if school.ssl else 'http'}://{school.host}:{school.port}"
        self.root = school.path_prefix or "/student"
        self.signing_in = signing_in

    def fetch(self, path, data=None, optional=False):
        request = self.client.build_request("GET" if data is None else "POST", self.origin + path, json=data)
        # Do not let automatic redirects buffer intermediate bodies.
        for _ in range(6):
            if request.url.copy_with(path="/", query=None, fragment=None) != httpx.URL(self.origin + "/"):
                # An expired session can lead to the school's separate identity provider.
                raise AdapterError(Code.SCHOOL_NOT_ALLOWED if self.signing_in else Code.SESSION_EXPIRED)
            response = self.client.send(request, stream=True)
            try:
                if response.next_request:
                    request = response.next_request
                    continue
                final = request.url.path
                if not self.signing_in and (response.status_code == 401 or final == self.root + "/login"):
                    raise AdapterError(Code.SESSION_EXPIRED)
                if optional and response.status_code in MISSING:
                    return None, final
                response.raise_for_status()
                return read_page(response, MAX_RESPONSE), final
            finally:
                response.close()
        raise AdapterError(Code.UPSTREAM_UNAVAILABLE)

    def json(self, path, data=None, optional=False):
        body, _ = self.fetch(self.root + path, data, optional)
        if body is None:
            return None
        result = json.loads(body)
        if not isinstance(result, dict):
            raise ValueError
        return result


def login(site, body):
    school = body.school
    username = body.username.strip()
    if not re.fullmatch(r"[A-Za-z0-9]{4,20}", username):
        raise AdapterError(Code.INVALID_REQUEST)
    if school.captcha_type:
        raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
    html, _ = site.fetch(school.login_url_path or site.root + "/login")
    captcha = page.captcha_flag(html)
    if captcha is None:
        raise ValueError
    if captcha:
        raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
    salt, _ = site.fetch(site.root + "/login-salt")
    salt = salt.strip()
    if not re.fullmatch(r"[A-Za-z0-9-]{8,64}", salt):
        raise ValueError
    # The school's own sign-in page defines this digest.
    digest = hashlib.sha1(f"{salt}-{body.password}".encode()).hexdigest()
    answer = site.json("/login", {"username": username, "password": digest, "captcha": ""})
    if answer.get("result") is not True:
        if answer.get("result") is not False:
            raise ValueError
        if "验证码" in str(answer.get("message")):
            raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
        raise AdapterError(Code.INVALID_CREDENTIALS)
    # Only a student account has this page. Staff accounts fail here.
    html, path = site.fetch(site.root + "/for-std/course-table")
    if path == site.root + "/login":
        raise ValueError
    page.semesters(html)
    cookies = "; ".join(f"{name}={value}" for name, value in site.client.cookies.items())
    return Session(canonical_username=username, cookies=cookies)


def grades(site, body):
    html, path = site.fetch(site.root + "/for-std/grade/sheet")
    semester = page.semester_id(html, body.year, body.term)
    if semester is None:
        return []
    student = page.path_number(path) or page.number(html, "studentId", "dataId")
    if student is None:
        raise ValueError
    data = site.json(f"/for-std/grade/sheet/info/{student}?semester={semester}")
    return records.grades(data, semester, body.term)


def schedule(site, body):
    table = "/for-std/course-table"
    html, path = site.fetch(site.root + table)
    semester = page.semester_id(html, body.year, body.term)
    if semester is None:
        return []
    person = page.number(html, "stdPersonId")
    if person is None:
        query = f"?semesterId={semester}&hasExperiment=true"
        printed = f"{table}/semester/{semester}/print-data"
        data = site.json(printed + query, optional=True)
        if data is None:
            student = page.path_number(path) or page.number(html, "dataId", "studentId")
            if student is None:
                raise ValueError
            data = site.json(f"{printed}/{student}{query}")
        return records.printed(data)

    category = page.number(html, "bizTypeId") or 2
    index = site.json(f"{table}/get-data?bizTypeId={category}&semesterId={semester}")
    lessons = records.published(index)
    if not lessons:
        return []
    layout = site.json("/ws/schedule-table/timetable-layout", {"timeTableLayoutId": index["timeTableLayoutId"]})
    datum = site.json("/ws/schedule-table/datum", {
        "lessonIds": lessons, "studentId": None, "stdPersonId": person, "weekIndex": None})
    return records.scheduled(datum["result"], layout["result"]["courseUnitList"])


def inspect_login(html):
    captcha = page.captcha_flag(html)
    if captcha is None:
        return "NO_FORM"
    return "CAPTCHA" if captcha else "OK"


def invoke(operation, raw, timeout, transport=None):
    if operation == "probe":
        school = Probe.model_validate(raw).school
        return probe(school, "/login" if school.path_prefix else "/student/login", inspect_login, transport)

    signing_in = operation == "session"
    body = (Login if signing_in else Query).model_validate(raw)
    with httpx.Client(trust_env=False, timeout=timeout, transport=transport or GuardedTransport(),
                      headers={"Accept-Encoding": "identity"}) as client:
        site = Site(client, body.school, signing_in)
        if signing_in:
            return login(site, body)
        for item in body.cookies.split(";"):
            name, separator, value = item.strip().partition("=")
            if not name or not separator or not item.isascii() or not item.isprintable():
                raise AdapterError(Code.INVALID_REQUEST)
            client.cookies.set(name, value)
        if operation == "grades":
            return Grades(year=body.year, term=body.term, grades=grades(site, body))
        return Schedule(year=body.year, term=body.term, courses=schedule(site, body))


def execute(operation, raw, timeout, transport=None):
    try:
        result = invoke(operation, raw, timeout, transport)
        if len(result.model_dump_json().encode()) > MAX_RESPONSE:
            raise ValueError
        return {"result": result.model_dump()}
    except AdapterError as exc:
        code = exc.code
    except (LookupError, TypeError, ValueError, AttributeError, OverflowError, httpx.CookieConflict):
        code = Code.UPSTREAM_CHANGED
    except Exception:
        code = Code.UPSTREAM_UNAVAILABLE
    return {"error": code}


if __name__ == "__main__":
    logging.disable()
    with redirect_stdout(None):
        result = execute(sys.argv[1], json.load(sys.stdin), float(sys.argv[2]))
    sys.stdout.buffer.write(json.dumps(result, ensure_ascii=False, allow_nan=False).encode())
