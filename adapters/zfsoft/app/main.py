import asyncio
import hashlib
import hmac
import logging
import math
import os
from importlib.metadata import version

from fastapi import APIRouter, Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.security import APIKeyHeader

from . import mapping
from .errors import ERRORS, AdapterError, Code, ErrorBody
from .guards import check_school
from .models import Grades, Health, Login, Query, Schedule, Session
from .sdk import SDK, run_sdk


def error(code: Code):
    status, message = ERRORS[code]
    return JSONResponse({"error_code": code, "message": message}, status_code=status)


def create_app(sdk: SDK = run_sdk) -> FastAPI:
    token = os.getenv("ZFSOFT_ADAPTER_TOKEN", "")
    if len(token.strip()) < 32:
        raise RuntimeError("ZFSOFT_ADAPTER_TOKEN must contain at least 32 characters")
    allowed = {item.strip().lower() for item in os.getenv("ZFSOFT_ALLOWED_HOSTS", "").split(",")}
    timeout = float(os.getenv("ZFSOFT_TIMEOUT_SECONDS", "15"))
    if not math.isfinite(timeout) or timeout <= 0:
        raise RuntimeError("ZFSOFT_TIMEOUT_SECONDS must be positive and finite")
    slots = asyncio.Semaphore(4)
    app = FastAPI(title="Experimental ZFSoft adapter", version="1.0.0",
                  openapi_url=None, redirect_slashes=False, debug=False)
    key = APIKeyHeader(name="X-Adapter-Token", auto_error=False)
    router = APIRouter(prefix="/v1", dependencies=[Depends(key)], responses={
        status: {"model": ErrorBody, "description": ", ".join(
            code for code, (number, _) in ERRORS.items() if number == status
        )} for status in (401, 403, 422, 501, 502)
    })

    @app.middleware("http")
    async def protect(request: Request, call_next):
        # Authenticate before JSON parsing, including malformed requests.
        if request.method != "GET" or request.scope["path"] != "/healthz":
            values = request.headers.getlist("X-Adapter-Token")
            if len(values) != 1 or not hmac.compare_digest(values[0].encode("latin1"), token.encode()):
                return error(Code.UNAUTHORIZED)
        try:
            response = await call_next(request)
        except Exception:
            return error(Code.UPSTREAM_UNAVAILABLE)
        response.headers["Cache-Control"] = "no-store"
        return response

    @app.exception_handler(RequestValidationError)
    @app.exception_handler(400)
    @app.exception_handler(404)
    @app.exception_handler(405)
    async def invalid(request, exc):
        return error(Code.INVALID_REQUEST)

    @app.exception_handler(AdapterError)
    async def failed(request, exc):
        return error(exc.code)

    async def call(operation, body):
        check_school(body.school, allowed)
        if isinstance(body, Login):
            digest = hashlib.sha256(body.username.encode()).hexdigest()[:12]
            logging.getLogger(__name__).info("Login request user_hash=%s", digest)
        # Include queueing in the deadline so a stalled school cannot build a backlog.
        async with asyncio.timeout(timeout), slots:
            raw = await sdk(operation, body, timeout)
        try:
            if operation == "session":
                return Session.model_validate(raw)
            if operation == "grades":
                return mapping.grades(body, raw)
            return mapping.schedule(body, raw)
        except (LookupError, ValueError, TypeError, OverflowError):
            raise AdapterError(Code.UPSTREAM_CHANGED) from None

    @app.get("/healthz")
    async def health() -> Health:
        return Health(status="ok", sdk=version("school-sdk"))

    @router.post("/session")
    async def session(body: Login) -> Session:
        return await call("session", body)

    @router.post("/grades")
    async def grades(body: Query) -> Grades:
        return await call("grades", body)

    @router.post("/schedule")
    async def schedule(body: Query) -> Schedule:
        return await call("schedule", body)

    app.include_router(router)
    return app
