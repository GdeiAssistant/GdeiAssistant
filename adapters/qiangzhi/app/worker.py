"""One isolated request. Only the result envelope goes to stdout."""

import json
import logging
import sys
from contextlib import redirect_stdout

import httpx

from adapters.common.network import GuardedTransport, read_page
from adapters.common.probe import probe

from .errors import AdapterError, Code
from .grades import grades
from .login import captcha, check_rejection, login, login_form
from .models import Grades, Login, Probe, Query, Schedule
from .page import check_term, parse
from .schedule import schedule


MAX_RESPONSE = 2 * 1024 * 1024


def fetch_page(client, origin, path, data, signing_in):
    request = client.build_request("GET" if data is None else "POST", origin + path, data=data)
    # Do not let automatic redirects buffer intermediate bodies.
    for _ in range(6):
        if request.url.copy_with(path="/", query=None, fragment=None) != httpx.URL(origin + "/"):
            raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
        response = client.send(request, stream=True)
        try:
            if response.next_request:
                request = response.next_request
                continue
            if response.status_code == 401 and not signing_in:
                raise AdapterError(Code.SESSION_EXPIRED)
            if signing_in and response.status_code in (401, 403):
                check_rejection(parse(read_page(response, MAX_RESPONSE)))
                raise ValueError
            response.raise_for_status()
            return read_page(response, MAX_RESPONSE), request.url.path
        finally:
            response.close()
    raise AdapterError(Code.UPSTREAM_UNAVAILABLE)


def query(fetch, body, prefix, operation):
    semester = f"{body.year}-{body.year + 1}-{body.term}"
    root = prefix + "/jsxsd"
    if operation == "grades":
        path = "/kscj/cjcx_list"
        data = {"kksj": semester, "kcxz": "", "kcmc": "", "xsfs": "all"}
    else:
        path = "/xskb/xskb_list.do"
        data = {"xnxq01id": semester, "zc": "", "jx0404id": "", "cj0701id": "", "demo": ""}
    html, _ = fetch(root + path, data)
    page = parse(html)
    if login_form(page):
        raise AdapterError(Code.SESSION_EXPIRED)
    check_term(page, semester)
    if operation == "grades":
        return Grades(year=body.year, term=body.term, grades=grades(page, semester, body.term))
    return Schedule(year=body.year, term=body.term, courses=schedule(page))


def inspect_login(html):
    page = parse(html)
    captcha(page)
    return "OK" if login_form(page) else "NO_FORM"


def invoke(operation, raw, timeout, transport=None):
    if operation == "probe":
        school = Probe.model_validate(raw).school
        path = "/" if school.login_variant == "sess" else "/jsxsd/"
        return probe(school, path, inspect_login, transport)

    signing_in = operation == "session"
    body = (Login if signing_in else Query).model_validate(raw)
    school = body.school
    prefix = school.path_prefix or ""
    origin = f"{'https' if school.ssl else 'http'}://{school.host}:{school.port}"
    with httpx.Client(trust_env=False, timeout=timeout, transport=transport or GuardedTransport(),
                      headers={"Accept-Encoding": "identity"}) as client:
        def fetch(path, data=None):
            return fetch_page(client, origin, path, data, signing_in)

        if signing_in:
            return login(fetch, client, body, prefix)
        for item in body.cookies.split(";"):
            name, separator, value = item.strip().partition("=")
            if not name or not separator or not item.isascii() or not item.isprintable():
                raise AdapterError(Code.INVALID_REQUEST)
            client.cookies.set(name, value)
        return query(fetch, body, prefix, operation)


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
