import asyncio
import json
import sys
from types import SimpleNamespace

import pytest

from adapters.qiangzhi.app import process
from adapters.qiangzhi.app.errors import AdapterError, Code
from adapters.qiangzhi.app.models import Login

SCHOOL = {"host": "campus.example.invalid", "port": 443, "ssl": True}
LOGIN = {"school": SCHOOL, "username": "Student01", "password": "<password>"}


def test_worker_protocol_without_network():
    body = Login(**(LOGIN | {"school": SCHOOL | {"captcha_type": "kap"}}))
    with pytest.raises(AdapterError) as error:
        asyncio.run(process.run_worker("session", body, 15))
    assert error.value.code == "CAPTCHA_UNSUPPORTED"


def test_worker_timeout_kills_and_reaps(monkeypatch):
    spawn = asyncio.create_subprocess_exec
    children = []

    async def hang(*args, **kwargs):
        for value in (LOGIN["username"], LOGIN["password"]):
            assert value not in str(args)
        assert kwargs["stderr"] == asyncio.subprocess.DEVNULL
        child = await spawn(sys.executable, "-c", "import time; time.sleep(30)", **kwargs)
        children.append(child)
        return child

    monkeypatch.setattr(asyncio, "create_subprocess_exec", hang)
    async def run():
        async with asyncio.timeout(0.2):
            await process.run_worker("session", Login(**LOGIN), 0.2)

    with pytest.raises(TimeoutError):
        asyncio.run(run())
    assert children[0].returncode != 0
    assert children[0].returncode is not None


@pytest.mark.parametrize(("status", "output", "error"), [
    (0, b'{"result": {"cookies":"sid=sample","canonical_username":"Student01"}}', None),
    (0, b'not json', "UPSTREAM_CHANGED"),
    (1, b'', "UPSTREAM_UNAVAILABLE"),
])
def test_process_result(monkeypatch, status, output, error):
    async def spawn(*args, **kwargs):
        async def communicate(payload):
            assert json.loads(payload)["password"] == LOGIN["password"]
            return output, None

        return SimpleNamespace(communicate=communicate, returncode=status)

    monkeypatch.setattr(asyncio, "create_subprocess_exec", spawn)
    call = process.run_worker("session", Login(**LOGIN), 15)
    if error:
        with pytest.raises(AdapterError) as exc:
            asyncio.run(call)
        assert exc.value.code == error
    else:
        assert asyncio.run(call) == {"cookies": "sid=sample", "canonical_username": "Student01"}
