import asyncio
import json
import sys
from pathlib import Path
from typing import Protocol

from .errors import AdapterError, Code
from .models import Login, Probe, Query


class Runner(Protocol):
    async def __call__(self, operation: str, body: Login | Probe | Query, timeout: float) -> object: ...


async def run_worker(operation: str, body: Login | Probe | Query, timeout: float) -> object:
    # Cancellation must also stop a blocked resolver or slow response stream.
    process = await asyncio.create_subprocess_exec(
        sys.executable, "-m", "adapters.qiangzhi.app.worker", operation, str(timeout),
        cwd=Path(__file__).resolve().parents[3],
        stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.DEVNULL,
    )
    try:
        output, _ = await process.communicate(body.model_dump_json().encode())
    finally:
        if process.returncode is None:
            process.kill()
            await process.communicate()
    if process.returncode:
        raise AdapterError(Code.UPSTREAM_UNAVAILABLE)
    try:
        envelope = json.loads(output)
    except ValueError:
        raise AdapterError(Code.UPSTREAM_CHANGED) from None
    if "error" in envelope:
        raise AdapterError(Code(envelope["error"]))
    return envelope["result"]
