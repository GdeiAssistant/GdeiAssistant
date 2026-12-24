from requests.adapters import HTTPAdapter
from urllib3.connection import HTTPConnection, HTTPSConnection
from urllib3.connectionpool import HTTPConnectionPool, HTTPSConnectionPool

from adapters.common.network import connect

from .errors import AdapterError, Code


class GuardedHTTP(HTTPConnection):
    def _new_conn(self):
        return connect(self.host, self.port, self.timeout)


class GuardedHTTPS(HTTPSConnection):
    def _new_conn(self):
        return connect(self.host, self.port, self.timeout)


class HTTPPool(HTTPConnectionPool):
    ConnectionCls = GuardedHTTP


class HTTPSPool(HTTPSConnectionPool):
    ConnectionCls = GuardedHTTPS


class GuardedAdapter(HTTPAdapter):
    def init_poolmanager(self, *args, **kwargs):
        super().init_poolmanager(*args, **kwargs)
        self.poolmanager.pool_classes_by_scheme = {"http": HTTPPool, "https": HTTPSPool}

    def send(self, request, **kwargs):
        request.headers["Accept-Encoding"] = "identity"
        request.headers.pop("Host", None)
        kwargs.update(proxies={}, verify=True)
        response = super().send(request, **kwargs)
        # Bound every body before the session buffers it, including redirects.
        try:
            if response.headers.get("Content-Encoding", "identity").lower() != "identity":
                raise AdapterError(Code.UPSTREAM_CHANGED)
            limit = 2 * 1024 * 1024
            data = bytearray()
            for chunk in response.iter_content(16384):
                if len(data) + len(chunk) > limit:
                    raise AdapterError(Code.UPSTREAM_CHANGED)
                data.extend(chunk)
            response._content = bytes(data)
            return response
        except Exception:
            response.close()
            raise
