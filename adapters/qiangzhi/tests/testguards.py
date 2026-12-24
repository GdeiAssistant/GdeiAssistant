import asyncio
import socket
import ssl
from types import SimpleNamespace
from unittest.mock import Mock

import httpx
import pytest

from adapters.common import guards, network
from adapters.common.errors import AdapterError, Code
from adapters.qiangzhi.app import worker


HOST = "jw.example.edu.cn"
PUBLIC = "93.184.216.34"


@pytest.mark.parametrize("host", [
    "edu.cn", "notedu.cn", ".edu.cn", "jw.example.edu.cn.", "jw.example.edu.cn.example.invalid",
    "user@jw.example.edu.cn", "*.example.edu.cn", "127.0.0.1", "[::1]", "jw..example.edu.cn",
    "jw:80.example.edu.cn", "-jw.example.edu.cn", "jw-.example.edu.cn", "jw_1.example.edu.cn",
    "学校.example.edu.cn", "a" * 64 + ".example.edu.cn", ("a" * 62 + ".") * 4 + "edu.cn",
])
def test_edu_names(monkeypatch, host):
    monkeypatch.setenv("QIANGZHI_HOST_POLICY", "edu-cn")
    monkeypatch.setenv("QIANGZHI_EXTRA_PORTS", host + ":8443")
    with pytest.raises(AdapterError) as exc:
        guards.HostPolicy("QIANGZHI").check_school(SimpleNamespace(host=host, port=8443))
    assert exc.value.code == Code.SCHOOL_NOT_ALLOWED


def test_invalid_policy(monkeypatch):
    monkeypatch.setenv("QIANGZHI_HOST_POLICY", "unknown")
    with pytest.raises(RuntimeError):
        guards.HostPolicy("QIANGZHI")


def answers(*ips):
    return [(socket.AF_INET6 if ":" in ip else socket.AF_INET, socket.SOCK_STREAM,
             socket.IPPROTO_TCP, "", (ip, 443)) for ip in ips]


@pytest.mark.parametrize("ip", [
    "0.0.0.0", "10.2.3.4", "100.64.0.1", "127.0.0.1", "169.254.169.254",
    "172.16.0.1", "192.168.0.1", "192.0.0.9", "192.0.2.1", "192.88.99.1", "198.18.0.1",
    "198.51.100.1", "203.0.113.1", "224.0.0.1", "240.0.0.1", "168.63.129.16",
    "::", "::1", "fe80::1", "fc00::1", "fd00::1", "ff02::1", "2001:db8::1", "3fff::1",
    "2001:2::1", "2001::1", "2002:abcd::1", "::ffff:93.184.216.34", "64:ff9b::1",
    "64:ff9b:1::1", "2003::5efe:102:304", "2003::200:5efe:102:304",
])
def test_mixed_answers_fail_before_connect(monkeypatch, ip):
    monkeypatch.setattr(socket, "getaddrinfo", Mock(return_value=answers(PUBLIC, ip)))
    create = Mock()
    monkeypatch.setattr(socket, "socket", create)
    with pytest.raises(AdapterError) as exc:
        network.connect(HOST, 443, 2)
    assert exc.value.code == Code.SCHOOL_NOT_ALLOWED
    create.assert_not_called()


@pytest.mark.parametrize("ip", [PUBLIC, "2003:abcd::1"])
def test_resolve_once_per_connection(monkeypatch, ip):
    lookup = Mock(side_effect=[answers(ip, PUBLIC), answers("127.0.0.1"), []])
    monkeypatch.setattr(socket, "getaddrinfo", lookup)
    create = Mock()
    monkeypatch.setattr(socket, "socket", create)
    sock = create.return_value
    sock.getpeername.return_value = (ip, 443)
    assert network.connect(HOST, 443, 2) is sock
    lookup.assert_called_once_with(HOST + ".", 443, type=socket.SOCK_STREAM)
    sock.connect.assert_called_once_with((ip, 443))
    sock.settimeout.assert_called_once_with(2)
    for _ in range(2):
        with pytest.raises(AdapterError):
            network.connect(HOST, 443, 2)
    assert lookup.call_count == 3
    assert create.call_count == 1


def test_unexpected_peer(monkeypatch):
    monkeypatch.setattr(socket, "getaddrinfo", Mock(return_value=answers(PUBLIC)))
    sock = Mock()
    monkeypatch.setattr(socket, "socket", Mock(return_value=sock))
    sock.getpeername.return_value = ("127.0.0.1", 443)
    with pytest.raises(AdapterError):
        network.connect(HOST, 443, 2)
    sock.close.assert_called_once()
    sock.send.assert_not_called()


def test_guarded_tls_and_host(monkeypatch):
    sock = Mock()
    connect = Mock(return_value=sock)
    monkeypatch.setattr(network, "connect", connect)
    tls = Mock()
    tls.recv.return_value = b"HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    tls.send.side_effect = len

    def wrap(context, connected, server_hostname):
        assert connected is sock
        assert context.check_hostname and context.verify_mode == ssl.CERT_REQUIRED
        assert server_hostname == HOST
        return tls

    monkeypatch.setattr(ssl.SSLContext, "wrap_socket", wrap)
    with httpx.Client(transport=network.GuardedTransport(), trust_env=False) as client:
        response = client.get("https://" + HOST + ":8443/", timeout=2)
    assert response.status_code == 200
    connect.assert_called_once_with(HOST, 8443, 2)
    assert b"Host: jw.example.edu.cn:8443" in tls.send.call_args.args[0]


@pytest.mark.parametrize("operation", ["probe", "session", "grades", "schedule"])
def test_worker_connections_guarded(monkeypatch, operation):
    lookup = Mock(return_value=answers("127.0.0.1"))
    monkeypatch.setattr(socket, "getaddrinfo", lookup)
    body = {"school": {"host": HOST, "port": 80, "ssl": False}}
    if operation == "session":
        body.update(username="Stud", password="example")
    elif operation != "probe":
        body.update(cookies="sid=sample", year=2025, term=1)
    assert worker.execute(operation, body, 3) == {"error": "SCHOOL_NOT_ALLOWED"}
    lookup.assert_called_once_with(HOST + ".", 80, type=socket.SOCK_STREAM)


def test_rolling_window(monkeypatch):
    now = 0
    monkeypatch.setattr(guards, "time", SimpleNamespace(monotonic=lambda: now))

    async def exercise():
        nonlocal now
        limits = guards.HostLimits()
        for now in range(12):
            async with limits.operation(HOST, 1):
                pass
        now = 59.5
        with pytest.raises(AdapterError) as exc:
            async with limits.operation(HOST, 1):
                pytest.fail("admitted a thirteenth request")
        assert exc.value.retry_after == 1
        now = 60
        async with limits.operation(HOST, 1):
            pass
        now = 121
        async with limits.operation("other.example.edu.cn", 1):
            assert HOST not in limits.starts
        assert not limits.active

    asyncio.run(exercise())


def test_global_limit_and_queue_timeout():
    from contextlib import AsyncExitStack

    async def exercise():
        limits = guards.HostLimits()
        async with AsyncExitStack() as running:
            for i in range(4):
                await running.enter_async_context(limits.operation(f"jw{i}.example.edu.cn", 2))
            with pytest.raises(TimeoutError):
                async with limits.operation(HOST, 0.01):
                    pytest.fail("admitted a fifth worker")
            assert HOST not in limits.active and HOST not in limits.starts
        async with limits.operation(HOST, 1):
            assert limits.active[HOST] == 1

    asyncio.run(exercise())


@pytest.mark.parametrize("mode", [None, "exact"])
def test_port_exceptions_do_not_extend_exact(monkeypatch, mode):
    if mode:
        monkeypatch.setenv("QIANGZHI_HOST_POLICY", mode)
    else:
        monkeypatch.delenv("QIANGZHI_HOST_POLICY", raising=False)
    monkeypatch.setenv("QIANGZHI_ALLOWED_HOSTS", HOST)
    monkeypatch.setenv("QIANGZHI_EXTRA_PORTS", HOST + ":8443")
    with pytest.raises(AdapterError):
        guards.HostPolicy("QIANGZHI").check_school(SimpleNamespace(host=HOST, port=8443))
