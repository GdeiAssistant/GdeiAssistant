import asyncio
import json
from pathlib import Path
from unittest.mock import AsyncMock

import httpx
import pytest

from adapters.supwisdom.app.main import create_app, run_worker

CONTRACT = Path(__file__).parents[1] / "contract"
TOKEN = "x" * 32
HOST = "campus.example.invalid"


def example(name):
    return json.loads((CONTRACT / f"{name}.json").read_text())


@pytest.fixture(autouse=True)
def settings(monkeypatch):
    monkeypatch.setenv("SUPWISDOM_ADAPTER_TOKEN", TOKEN)
    monkeypatch.setenv("SUPWISDOM_ALLOWED_HOSTS", HOST)


def post(app, path, body, token=TOKEN):
    async def run():
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app=app), base_url="http://adapter.example.invalid",
                                     headers={"X-Adapter-Token": token}) as client:
            return await client.post(path, json=body)

    return asyncio.run(run())


def test_contract():
    assert create_app(AsyncMock()).openapi() == example("openapi")


@pytest.mark.parametrize("route", ["session", "grades", "schedule"])
def test_examples(route):
    runner = AsyncMock(return_value=example(f"{route}-response"))
    body = example(f"{route}-request")
    response = post(create_app(runner), f"/v1/{route}", body)
    assert (response.status_code, response.json()) == (200, example(f"{route}-response"))
    assert runner.await_args.args[0] == route
    assert post(create_app(runner), f"/v1/{route}", body, "z" * 32).status_code == 401
    # This adapter has a single sign-in form.
    body["school"]["login_variant"] = "encoded"
    assert post(create_app(runner), f"/v1/{route}", body).status_code == 422
    runner.assert_awaited_once()


def test_own_settings(monkeypatch):
    runner = AsyncMock(return_value={"passed": True, "reason": "OK"})
    body = {"school": {"host": "jw.example.edu.cn", "port": 443, "ssl": True}}
    assert post(create_app(runner), "/v1/probe", body).status_code == 403
    monkeypatch.setenv("SUPWISDOM_HOST_POLICY", "edu-cn")
    assert post(create_app(runner), "/v1/probe", body).json() == {"result": {"passed": True, "reason": "OK"}}
    monkeypatch.setenv("SUPWISDOM_ADAPTER_TOKEN", "x" * 31)
    with pytest.raises(RuntimeError, match="SUPWISDOM_ADAPTER_TOKEN"):
        create_app()


def test_worker_module_starts():
    # captcha_type is refused before any network access.
    body = example("session-request")
    body["school"]["captcha_type"] = "captcha"
    response = post(create_app(run_worker), "/v1/session", body)
    assert (response.status_code, response.json()["error_code"]) == (501, "CAPTCHA_UNSUPPORTED")
