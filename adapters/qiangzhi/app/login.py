import base64
import re

from .errors import AdapterError, Code
from .models import Session
from .page import normalized, parse


REJECTION = re.compile(
    r"(?:(?:用户名|用户|账号|帐号|学号)(?:或|和|与|、)?)?密码(?:输入)?(?:有误|错误|不正确)"
    r"(?=$|[。！!，,])"
)
CAPTCHA = re.compile(r"captcha|verifycode|randcode|randomcode|validatecode|checkcode|yzm|验证码", re.I)


def encoded(username, password):
    return "%%%".join(base64.b64encode(value.encode("utf-8")).decode("ascii")
                      for value in (username, password))


def interleave(username, password, key):
    scode, sxh = key.strip().split("#")
    value = username + "%%%" + password
    length = min(20, len(value))
    if not re.fullmatch(r"[!-~]+", scode) or not re.fullmatch(r"[0-9]+", sxh) or len(sxh) < length:
        raise ValueError
    # The form uses JavaScript character offsets. Reject surrogate pairs.
    if any(ord(c) > 0xffff for c in value):
        raise ValueError
    offset = 0
    pieces = []
    for char, width in zip(value[:length], sxh):
        end = offset + int(width)
        if end > len(scode):
            raise ValueError
        pieces.extend((char, scode[offset:end]))
        offset = end
    return "".join(pieces) + value[length:]


def captcha(page):
    for node in page.nodes():
        if node.tag in {"img", "input"}:
            identifiers = [node.attrs.get(k) or "" for k in ("id", "name", "src", "alt", "placeholder")]
            if CAPTCHA.search(" ".join(identifiers)) or "rnd" in identifiers:
                raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
    if re.search(r"验证码(?:错误|不正确|有误)|请输入验证码", normalized(page.text())):
        raise AdapterError(Code.CAPTCHA_UNSUPPORTED)


def login_form(page):
    for node in page.nodes("input"):
        if (node.attrs.get("type") or "").lower() == "password" or node.attrs.get("id") == "userPassword":
            return True
    return any(form.attrs.get("id") == "loginForm" for form in page.nodes("form"))


def main_frame(frames, main):
    return any((node.attrs.get("src") or "").partition("?")[0] in main for node in frames)


def student_page(page, root, path):
    main = {root + "/framework/" + name for name in (
        "xsMain.jsp", "xsMainV.jsp", "xsMainV.htmlx", "xsMain_new.htmlx",
    )}
    frames = [node for node in page.nodes() if node.tag in ("frame", "iframe")]
    if main_frame(frames, main):
        return True
    links = list(page.nodes("a"))
    logout = any(a.text() in {"退出", "退出登录", "注销"} for a in links)
    if path in main and (frames or logout):
        return True
    return logout and any((a.attrs.get("href") or "").partition("?")[0] == root + "/xskb/xskb_list.do"
                          for a in links)


def check_rejection(page):
    captcha(page)
    if REJECTION.search(normalized(page.text())):
        raise AdapterError(Code.INVALID_CREDENTIALS)


def check_login(page, root, path, username):
    check_rejection(page)
    if login_form(page) or not student_page(page, root, path):
        raise ValueError
    for node in page.nodes("input"):
        if node.attrs.get("name") == "xh" and node.attrs.get("value") != username:
            raise ValueError


def credentials(fetch, form, body, prefix, username):
    root = prefix + "/jsxsd"
    target = root + "/xk/LoginToXk"
    if body.school.login_variant == "sess":
        target = prefix + "/Logon.do?method=logon"
    actions = {node.attrs["action"] for node in form.nodes("form") if node.attrs.get("action")}
    if actions and target not in actions:
        raise ValueError
    if body.school.login_variant == "encoded":
        return target, encoded(username, body.password)
    key, _ = fetch(target + "&flag=sess", {})
    captcha(parse(key))
    return target, interleave(username, body.password, key)


def login(fetch, client, body, prefix):
    school = body.school
    if school.captcha_type:
        raise AdapterError(Code.CAPTCHA_UNSUPPORTED)
    username = body.username.strip()
    if not re.fullmatch(r"[A-Za-z0-9]{4,20}", username):
        raise AdapterError(Code.INVALID_REQUEST)
    root = prefix + "/jsxsd"
    default_page = prefix if school.login_variant == "sess" else root
    html, _ = fetch(school.login_url_path or default_page + "/")
    form = parse(html)
    captcha(form)
    if not login_form(form):
        raise ValueError
    target, payload = credentials(fetch, form, body, prefix, username)
    html, path = fetch(target, {"encoded": payload})
    check_login(parse(html), root, path, username)
    cookies = "; ".join(f"{name}={value}" for name, value in client.cookies.items())
    return Session(canonical_username=username, cookies=cookies)
