from typing import Literal

import httpx
from pydantic import BaseModel, ConfigDict

from .errors import AdapterError, Code
from .network import GuardedTransport, read_page


class ProbeResult(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)

    passed: bool
    reason: Literal["OK", "CAPTCHA", "NO_FORM", "HTTP_STATUS", "REDIRECT_LIMIT", "INVALID_PAGE"]


class ProbeResponse(BaseModel):
    result: ProbeResult


def inspect_page(transport, origin, path, inspect_login):
    # Direct transport calls have no cookie jar or automatic redirect handling.
    url = origin.copy_with(path=path)
    for _ in range(3):
        if url.copy_with(path="/", query=None, fragment=None) != origin:
            raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
        request = httpx.Request("GET", url, headers={"Accept-Encoding": "identity"},
                                extensions={"timeout": httpx.Timeout(3, connect=2).as_dict()})
        response = transport.handle_request(request)
        try:
            if response.has_redirect_location:
                url = url.join(response.headers["location"])
                continue
            if response.status_code != 200:
                return "HTTP_STATUS"
            return inspect_login(read_page(response, 256 * 1024))
        finally:
            response.close()
    return "REDIRECT_LIMIT"


def probe(school, default_path, inspect_login, transport=None):
    origin = httpx.URL(f"{'https' if school.ssl else 'http'}://{school.host}:{school.port}/")
    path = school.login_url_path or (school.path_prefix or "") + default_path
    try:
        with transport or GuardedTransport() as upstream:
            reason = inspect_page(upstream, origin, path, inspect_login)
    except AdapterError as exc:
        if exc.code != Code.CAPTCHA_UNSUPPORTED:
            raise
        reason = "CAPTCHA"
    except (ValueError, httpx.InvalidURL):
        reason = "INVALID_PAGE"
    return ProbeResult(passed=reason == "OK", reason=reason)
