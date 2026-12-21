import re

from .errors import AdapterError, Code
from .models import School


LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
PREFIX = re.compile(r"(?:/[A-Za-z0-9._~-]+){1,4}")
PATH = re.compile(r"/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*")


def check_school(school: School, allowed: set[str]):
    host = school.host.lower()
    # Require a DNS name and exclude numeric and hexadecimal IP notations.
    labels = host.split(".")
    if (not school.host.isascii() or len(host) > 253
            or not all(LABEL.fullmatch(label) for label in labels)
            or re.fullmatch(r"(?:0x[0-9a-f]+|[0-9]+)", labels[-1])):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
    if f"{host}:{school.port}" not in allowed and not (
        host in allowed and school.port in (80, 443)
    ):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
    check_paths(school)


def check_paths(school: School):
    prefix = school.path_prefix
    if prefix is not None and (not PREFIX.fullmatch(prefix) or {".", ".."}.intersection(prefix.split("/"))):
        raise AdapterError(Code.INVALID_REQUEST)
    path = school.login_url_path
    if path is not None and (not PATH.fullmatch(path) or {".", ".."}.intersection(path.split("/"))):
        raise AdapterError(Code.SCHOOL_NOT_ALLOWED)
