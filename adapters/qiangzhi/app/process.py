from functools import partial

from adapters.common.process import Runner, run_module

run_worker = partial(run_module, "adapters.qiangzhi.app.worker")

__all__ = ["Runner", "run_worker"]
