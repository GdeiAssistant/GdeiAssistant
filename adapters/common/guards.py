import asyncio
import math
import os
import re
import time
from collections import Counter, deque
from contextlib import asynccontextmanager

from .errors import AdapterError, Code


LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
PREFIX = re.compile(r"(?:/[A-Za-z0-9._~-]+){1,4}")
PATH = re.compile(r"/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*")


def check_name(name):
    host = name.lower()
    labels = host.split(".")
    if (not name.isascii() or len(host) > 253
            or not all(LABEL.fullmatch(label) for label in labels)
            or re.fullmatch(r"(?:0x[0-9a-f]+|[0-9]+)", labels[-1])):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
    return host


class HostPolicy:
    def __init__(self, kind):
        self.mode = os.getenv(f"{kind}_HOST_POLICY", "exact")
        if self.mode not in ("exact", "edu-cn"):
            raise RuntimeError(f"{kind}_HOST_POLICY must be exact or edu-cn")
        setting = "ALLOWED_HOSTS" if self.mode == "exact" else "EXTRA_PORTS"
        self.entries = {item.strip().lower() for item in os.getenv(f"{kind}_{setting}", "").split(",")}

    def check_school(self, school):
        host = check_name(school.host)
        pair = f"{host}:{school.port}" in self.entries
        standard = school.port in (80, 443)
        if self.mode == "exact":
            allowed = pair or (host in self.entries and standard)
        else:
            allowed = host.endswith(".edu.cn") and (standard or pair)
        if not allowed:
            raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
        check_paths(school)
        return host


def check_paths(school):
    prefix = school.path_prefix
    if prefix is not None and (not PREFIX.fullmatch(prefix) or {".", ".."}.intersection(prefix.split("/"))):
        raise AdapterError(Code.INVALID_REQUEST)
    path = school.login_url_path
    if path is not None and (not PATH.fullmatch(path) or {".", ".."}.intersection(path.split("/"))):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)


class HostLimits:
    """One event loop per adapter. Count starts in a rolling 60-second window."""

    def __init__(self):
        self.slots = asyncio.Semaphore(4)
        self.active = Counter()
        self.starts = {}
        self.expiry = deque()

    def check_window(self, host, now):
        while self.expiry and self.expiry[0][0] <= now:
            _, key = self.expiry.popleft()
            self.starts[key].popleft()
            if not self.starts[key]:
                del self.starts[key]
        recent = self.starts.get(host)
        if recent and len(recent) >= 12:
            raise AdapterError(Code.RATE_LIMITED, math.ceil(recent[0] - now))

    @asynccontextmanager
    async def operation(self, host, timeout):
        self.check_window(host, time.monotonic())
        if self.active[host] >= 2:
            raise AdapterError(Code.RATE_LIMITED, 1)
        self.active[host] += 1
        try:
            async with asyncio.timeout(timeout), self.slots:
                now = time.monotonic()
                self.check_window(host, now)
                self.starts.setdefault(host, deque()).append(now + 60)
                self.expiry.append((now + 60, host))
                yield
        finally:
            self.active[host] -= 1
            if not self.active[host]:
                del self.active[host]
