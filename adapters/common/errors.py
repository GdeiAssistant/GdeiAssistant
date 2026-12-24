from enum import StrEnum

from fastapi.responses import JSONResponse
from pydantic import BaseModel


class Code(StrEnum):
    UNAUTHORIZED = "UNAUTHORIZED"
    INVALID_REQUEST = "INVALID_REQUEST"
    SCHOOL_NOT_ALLOWED = "SCHOOL_NOT_ALLOWED"
    RATE_LIMITED = "RATE_LIMITED"
    INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    SESSION_EXPIRED = "SESSION_EXPIRED"
    CAPTCHA_UNSUPPORTED = "CAPTCHA_UNSUPPORTED"
    UPSTREAM_UNAVAILABLE = "UPSTREAM_UNAVAILABLE"
    UPSTREAM_CHANGED = "UPSTREAM_CHANGED"


ERRORS = {
    Code.UNAUTHORIZED: (401, "Invalid adapter token."),
    Code.INVALID_REQUEST: (422, "Invalid request."),
    Code.SCHOOL_NOT_ALLOWED: (403, "School or login path is not allowed."),
    Code.RATE_LIMITED: (429, "School request limit reached."),
    Code.INVALID_CREDENTIALS: (401, "Login rejected."),
    Code.SESSION_EXPIRED: (401, "Session expired."),
    Code.CAPTCHA_UNSUPPORTED: (501, "Captcha solver unavailable."),
    Code.UPSTREAM_UNAVAILABLE: (502, "School service unavailable."),
    Code.UPSTREAM_CHANGED: (502, "Unexpected school response."),
}


class ErrorBody(BaseModel):
    error_code: Code
    message: str


class AdapterError(Exception):
    def __init__(self, code: Code, retry_after: int | None = None):
        self.retry_after = retry_after
        self.code = code
        super().__init__(code)


def error(code: Code, retry_after=None):
    status, message = ERRORS[code]
    headers = {"Cache-Control": "no-store"}
    if retry_after is not None:
        headers["Retry-After"] = str(retry_after)
    return JSONResponse({"error_code": code, "message": message}, status_code=status, headers=headers)


def error_responses():
    responses = {
        status: {"model": ErrorBody, "description": ", ".join(
            code for code, (number, _) in ERRORS.items() if number == status
        )} for status in (401, 403, 422, 429, 501, 502)
    }
    responses[429]["headers"] = {
        "Retry-After": {"description": "Seconds until retry", "schema": {"type": "integer"}}
    }
    return responses
