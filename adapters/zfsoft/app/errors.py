from enum import StrEnum

from pydantic import BaseModel


class Code(StrEnum):
    UNAUTHORIZED = "UNAUTHORIZED"
    INVALID_REQUEST = "INVALID_REQUEST"
    SCHOOL_NOT_ALLOWED = "SCHOOL_NOT_ALLOWED"
    INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    SESSION_EXPIRED = "SESSION_EXPIRED"
    CAPTCHA_UNSUPPORTED = "CAPTCHA_UNSUPPORTED"
    UPSTREAM_UNAVAILABLE = "UPSTREAM_UNAVAILABLE"
    UPSTREAM_CHANGED = "UPSTREAM_CHANGED"


ERRORS = {
    Code.UNAUTHORIZED: (401, "Invalid adapter token."),
    Code.INVALID_REQUEST: (422, "Invalid request."),
    Code.SCHOOL_NOT_ALLOWED: (403, "School or login path is not allowed."),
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
    def __init__(self, code: Code):
        self.code = code
        super().__init__(code)
