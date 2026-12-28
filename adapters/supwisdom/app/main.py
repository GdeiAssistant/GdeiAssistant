from functools import partial

from fastapi import FastAPI

from adapters.common import models
from adapters.common.process import Runner, run_module
from adapters.common.service import build_app

run_worker = partial(run_module, "adapters.supwisdom.app.worker")


def create_app(run: Runner = run_worker) -> FastAPI:
    return build_app("SUPWISDOM", "Supwisdom", models, run)
