from fastapi import FastAPI

from adapters.common.service import build_app

from . import models
from .process import Runner, run_worker


def create_app(run: Runner = run_worker) -> FastAPI:
    return build_app("QIANGZHI", "QiangZhi", models, run)
