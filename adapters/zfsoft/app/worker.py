"""One SDK call per process. Only the result envelope goes to stdout."""

import json
import re
import sys
from contextlib import redirect_stdout
from datetime import datetime, timedelta, timezone
from html.parser import HTMLParser
from urllib.parse import urlsplit

from school_sdk import SchoolClient, UserClient
from school_sdk.client.api.score import Score
from school_sdk.client.exceptions import LoginException
from school_sdk.client.utils import user_is_login
from school_sdk.config import URL_ENDPOINT

from adapters.common.probe import probe

from .errors import AdapterError, Code
from .models import Probe
from .transport import GuardedAdapter


def guard_transport(session, school, timeout, login):
    # All SDK crawlers share this session. Session.send also sees each redirect.
    session.trust_env = False
    session.max_redirects = 5
    session.mount("https://", GuardedAdapter(max_retries=0))
    session.mount("http://", GuardedAdapter(max_retries=0))
    send = session.send
    remaining = 18
    scheme = "https" if school["ssl"] else "http"

    def checked_send(request, **kwargs):
        nonlocal remaining
        if not remaining:
            raise AdapterError(Code.UPSTREAM_UNAVAILABLE)
        remaining -= 1
        url = urlsplit(request.url)
        port = url.port if url.port is not None else (443 if url.scheme == "https" else 80)
        if (url.scheme != scheme or url.hostname != school["host"].lower()
                or port != school["port"] or url.username is not None):
            raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
        kwargs["timeout"] = timeout
        response = send(request, **kwargs)
        if response.status_code == 401:
            raise AdapterError(Code.INVALID_CREDENTIALS if login else Code.SESSION_EXPIRED)
        response.raise_for_status()
        return response

    session.send = checked_send


def cohort_year(value):
    if not isinstance(value, str) or not re.fullmatch(r"[0-9]{4}", value.strip()):
        return None
    year = int(value)
    current = datetime.now(timezone(timedelta(hours=8))).year
    return year if current - 20 <= year <= current else None


def prefix_endpoints(endpoints, prefix):
    if isinstance(endpoints, str):
        # Empty entries mark endpoints the SDK does not use; keep them empty.
        return prefix + "/" + endpoints.lstrip("/") if endpoints else endpoints
    return {key: prefix_endpoints(value, prefix) for key, value in endpoints.items()}


class LoginPage(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()

    def handle_starttag(self, tag, attrs):
        self.ids.update(value for key, value in attrs if key == "id")


def inspect_login(html):
    page = LoginPage()
    page.feed(html)
    page.close()
    if "yzm" in page.ids or "zfdun_captcha" in html:
        return "CAPTCHA"
    return "OK" if "yhm" in page.ids else "NO_FORM"


def invoke(operation, body, timeout):
    if operation == "probe":
        school = Probe.model_validate(body).school
        return probe(school, URL_ENDPOINT["LOGIN"]["INDEX"], inspect_login).model_dump()
    return invoke_sdk(operation, body, timeout)


def login_session(user, body):
    user.login()
    try:
        profile = user.get_info()
        number = profile["student_number"]
    except (LookupError, TypeError, AttributeError, ValueError):
        raise AdapterError(Code.INVALID_CREDENTIALS) from None
    number = number.strip() if isinstance(number, str) else ""
    if not re.fullmatch(r"[A-Za-z0-9]{4,20}", number) or number != body["username"].strip():
        raise AdapterError(Code.INVALID_CREDENTIALS)
    cookies = "; ".join(f"{key}={value}" for key, value in user.get_cookies().items())
    return {"canonical_username": number, "cookies": cookies,
            "cohort_year": cohort_year(profile.get("grade"))}


def invoke_sdk(operation, body, timeout):
    school = body["school"].copy()
    prefix = school.pop("path_prefix", None)
    captcha = school.get("captcha_type")
    login = operation == "session"
    if login and captcha in ("kap", "kaptcha"):
        raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
    endpoints = prefix_endpoints(URL_ENDPOINT, prefix) if prefix else URL_ENDPOINT
    # 1.9.0 reads LOGIN.INDEX, even when login_url_path is configured.
    if path := school.get("login_url_path"):
        endpoints = {**endpoints, "LOGIN": {**endpoints["LOGIN"], "INDEX": path}}
    client = SchoolClient(**school, exist_verify=bool(captcha), retry=1,
                          timeout=timeout, url_endpoints=endpoints)
    user = UserClient(client, account=body.get("username"), password=body.get("password"))
    with user._http as session:
        guard_transport(session, school, timeout, login)
        if login:
            return login_session(user, body)

        # check_session() would attempt a password login on expiry.
        user.set_cookies(body["cookies"])
        # UserClient.get_score returns a dictionary keyed by course name.
        fetch = Score(user).get_score_list if operation == "grades" else user.get_schedule
        return fetch(year=body["year"], term=body["term"])


def execute(operation, body, timeout):
    try:
        return {"result": invoke(operation, body, timeout)}
    except AdapterError as exc:
        code = exc.code
    except LoginException:
        code = Code.INVALID_CREDENTIALS if operation == "session" else Code.SESSION_EXPIRED
    except ImportError:
        code = Code.CAPTCHA_UNSUPPORTED if operation == "session" else Code.UPSTREAM_UNAVAILABLE
    except json.JSONDecodeError as exc:
        # get_score() calls Response.json() even if redirected to a login page.
        expired = operation != "session" and not user_is_login(None, exc.doc)
        code = Code.SESSION_EXPIRED if expired else Code.UPSTREAM_CHANGED
    except (LookupError, TypeError, ValueError, AttributeError, OverflowError):
        code = Code.UPSTREAM_CHANGED
    except Exception:
        code = Code.UPSTREAM_UNAVAILABLE
    return {"error": code}


if __name__ == "__main__":
    with redirect_stdout(None):
        result = execute(sys.argv[1], json.load(sys.stdin), float(sys.argv[2]))
    try:
        output = json.dumps(result, allow_nan=False)
    except (ValueError, TypeError):
        output = json.dumps({"error": Code.UPSTREAM_CHANGED})
    sys.stdout.write(output)
