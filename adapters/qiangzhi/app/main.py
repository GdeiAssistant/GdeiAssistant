import asyncio
import hmac
import math
import os

from fastapi import APIRouter, Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.security import APIKeyHeader

from .errors import ERRORS, AdapterError, Code, ErrorBody
from .guards import check_school
from .models import Grades, Health, Login, Query, Schedule, Session
from .process import Runner, run_worker


MAX_REQUEST = 64 * 1024


def error(code: Code):
    status, message = ERRORS[code]
    return JSONResponse({"error_code": code, "message": message}, status_code=status,
                        headers={"Cache-Control": "no-store"})


class Protect:
    def __init__(self, app, token):
        self.app = app
        self.token = token.encode()

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http" or (scope["method"] == "GET" and scope["path"] == "/healthz"):
            return await self.app(scope, receive, send)
        request = Request(scope, receive)
        values = request.headers.getlist("X-Adapter-Token")
        if len(values) != 1 or not hmac.compare_digest(values[0].encode("latin1"), self.token):
            return await error(Code.UNAUTHORIZED)(scope, receive, send)
        if request.headers.get("content-type", "").partition(";")[0].strip().lower() != "application/json":
            return await error(Code.INVALID_REQUEST)(scope, receive, send)

        # Bound the body before framework parsing, including chunked requests.
        data = bytearray()
        async for chunk in request.stream():
            if len(data) + len(chunk) > MAX_REQUEST:
                return await error(Code.INVALID_REQUEST)(scope, receive, send)
            data.extend(chunk)

        async def replay():
            nonlocal data
            if data is None:
                return await receive()
            body, data = bytes(data), None
            return {"type": "http.request", "body": body}

        return await self.app(scope, replay, send)


def create_app(run: Runner = run_worker) -> FastAPI:
    token = os.getenv("QIANGZHI_ADAPTER_TOKEN", "")
    if len(token.strip()) < 32:
        raise RuntimeError("QIANGZHI_ADAPTER_TOKEN must contain at least 32 characters")
    allowed = {item.strip().lower() for item in os.getenv("QIANGZHI_ALLOWED_HOSTS", "").split(",")}
    timeout = float(os.getenv("QIANGZHI_TIMEOUT_SECONDS", "15"))
    if not math.isfinite(timeout) or timeout <= 0:
        raise RuntimeError("QIANGZHI_TIMEOUT_SECONDS must be positive and finite")
    slots = asyncio.Semaphore(4)
    app = FastAPI(title="EXPERIMENTAL QiangZhi adapter", version="1.0.0",
                  openapi_url=None, redirect_slashes=False, debug=False)
    key = APIKeyHeader(name="X-Adapter-Token", auto_error=False)
    router = APIRouter(prefix="/v1", dependencies=[Depends(key)], responses={
        status: {"model": ErrorBody, "description": ", ".join(
            code for code, (number, _) in ERRORS.items() if number == status
        )} for status in (401, 403, 422, 501, 502)
    })

    @app.middleware("http")
    async def sanitize(request: Request, call_next):
        try:
            response = await call_next(request)
        except Exception:
            return error(Code.UPSTREAM_UNAVAILABLE)
        response.headers["Cache-Control"] = "no-store"
        return response

    app.add_middleware(Protect, token=token)

    @app.exception_handler(RequestValidationError)
    @app.exception_handler(400)
    @app.exception_handler(404)
    @app.exception_handler(405)
    async def invalid(request, exc):
        return error(Code.INVALID_REQUEST)

    @app.exception_handler(AdapterError)
    async def failed(request, exc):
        return error(exc.code)

    async def call(operation, body, model):
        check_school(body.school, allowed)
        async with asyncio.timeout(timeout), slots:
            raw = await run(operation, body, timeout)
        try:
            return model.model_validate(raw)
        except ValueError:
            raise AdapterError(Code.UPSTREAM_CHANGED) from None

    @app.get("/healthz")
    async def health() -> Health:
        return Health(status="ok", sdk="builtin-1.0.0")

    @router.post("/session")
    async def session(body: Login) -> Session:
        return await call("session", body, Session)

    @router.post("/grades")
    async def grades(body: Query) -> Grades:
        return await call("grades", body, Grades)

    @router.post("/schedule")
    async def schedule(body: Query) -> Schedule:
        return await call("schedule", body, Schedule)

    app.include_router(router)
    return app
