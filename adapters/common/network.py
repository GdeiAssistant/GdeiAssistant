"""Resolve once per socket. The HTTP clients retain the original DNS origin."""

import socket
from concurrent.futures import Future
from ipaddress import ip_address, ip_network
from threading import Thread

import httpcore
import httpx
from httpcore._backends.sync import SyncStream

from .errors import AdapterError, Code


# Cover special-purpose exceptions that vary across Python patch versions.
EXCLUDED = tuple(map(ip_network, (
    "168.63.129.16/32", "192.0.0.0/24", "192.88.99.0/24",
    "2001::/23", "2001:db8::/32", "2002::/16", "3fff::/20",
)))
GLOBAL_V6 = ip_network("2000::/3")


def public(address):
    if not address.is_global or address.is_multicast or address.is_reserved:
        return False
    if address.version == 6:
        # Only native global unicast. Exclude ISATAP interface identifiers.
        if address not in GLOBAL_V6 or address.packed[8:12] in (b"\x00\x00^\xfe", b"\x02\x00^\xfe"):
            return False
    return not any(address in network for network in EXCLUDED)


def resolve(host, port):
    # A blocked system resolver dies with this one-operation worker.
    result = Future()

    def lookup():
        try:
            result.set_result(socket.getaddrinfo(host + ".", port, type=socket.SOCK_STREAM))
        except OSError as exc:
            result.set_exception(exc)

    Thread(target=lookup, daemon=True).start()
    addresses = [ip_address(answer[4][0]) for answer in result.result(timeout=2)]
    if not addresses or not all(map(public, addresses)):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
    return addresses[0]


def connect(host, port, timeout):
    address = resolve(host, port)
    family = socket.AF_INET6 if address.version == 6 else socket.AF_INET
    sock = socket.socket(family, socket.SOCK_STREAM)
    try:
        sock.settimeout(timeout)
        sock.connect((str(address), port))
        peer, peer_port = sock.getpeername()[:2]
        if ip_address(peer) != address or peer_port != port:
            raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
        return sock
    except Exception:
        sock.close()
        raise


class Backend(httpcore.SyncBackend):
    def connect_tcp(self, host, port, timeout=None, local_address=None, socket_options=None):
        return SyncStream(connect(host, port, timeout))


class GuardedTransport(httpx.HTTPTransport):
    def __init__(self):
        self._pool = httpcore.ConnectionPool(
            ssl_context=httpx.create_ssl_context(trust_env=False),
            network_backend=Backend(), retries=0,
        )


def read_page(response, limit):
    if response.headers.get("content-encoding", "identity").lower() != "identity":
        raise ValueError
    if int(response.headers.get("content-length", "0")) > limit:
        raise ValueError
    data = bytearray()
    for chunk in response.iter_bytes():
        if len(data) + len(chunk) > limit:
            raise ValueError
        data.extend(chunk)
    encoding = response.charset_encoding or "utf-8"
    if encoding.lower() not in {"utf-8", "utf8", "gb2312", "gbk", "gb18030"}:
        raise ValueError
    return data.decode(encoding)
