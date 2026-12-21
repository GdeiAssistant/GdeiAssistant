import hmac
import math
import os
from importlib.metadata import version

from fastapi import APIRouter, Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.security import APIKeyHeader

from adapters.common.errors import AdapterError, Code, error, error_responses
from adapters.common.guards import HostLimits, HostPolicy
from adapters.common.probe import ProbeResponse, ProbeResult

from . import mapping
from .models import Grades, Health, Login, Probe, Query, Schedule, Session
from .sdk import SDK, run_sdk


def create_app(sdk: SDK = run_sdk) -> FastAPI:
    token = os.getenv("ZFSOFT_ADAPTER_TOKEN", "")
    if len(token.strip()) < 32:
        raise RuntimeError("ZFSOFT_ADAPTER_TOKEN must contain at least 32 characters")
    policy = HostPolicy("ZFSOFT")
    timeout = float(os.getenv("ZFSOFT_TIMEOUT_SECONDS", "15"))
    if not math.isfinite(timeout) or timeout <= 0:
        raise RuntimeError("ZFSOFT_TIMEOUT_SECONDS must be positive and finite")
    limits = HostLimits()
    app = FastAPI(title="Experimental ZFSoft adapter", version="1.0.0",
                  openapi_url=None, redirect_slashes=False, debug=False)
    key = APIKeyHeader(name="X-Adapter-Token", auto_error=False)
    router = APIRouter(prefix="/v1", dependencies=[Depends(key)], responses=error_responses())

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
        return error(exc.code, exc.retry_after)

    async def call(operation, body):
        host = policy.check_school(body.school)
        deadline = min(timeout, 8) if operation == "probe" else timeout
        async with limits.operation(host, deadline):
            raw = await sdk(operation, body, deadline)
        try:
            if operation == "probe":
                return ProbeResult.model_validate(raw)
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

    @router.post("/probe")
    async def probe(body: Probe) -> ProbeResponse:
        return ProbeResponse(result=await call("probe", body))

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
