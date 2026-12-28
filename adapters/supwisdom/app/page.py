"""Facts read from the server-rendered pages of the student site."""

import re
from html.parser import HTMLParser


CAPTCHA_FLAG = re.compile(r"\bNEED_CAPTCHA\s*=\s*['\"]?(\w*)")
SEMESTER = re.compile(r"(\d{4})\s*-\s*(\d{4})\s*(?:学年)?\s*[-\s]?\s*第?([123一二三])\s*(?:学期)?")
SEASON = re.compile(r"(\d{4})\s*-\s*(\d{4})\s*(?:学年)?\s*[-\s]?\s*([秋春夏])季?\s*(?:学期)?")
TERMS = {"1": 1, "2": 2, "3": 3, "一": 1, "二": 2, "三": 3, "秋": 1, "春": 2, "夏": 3}


class Selects(HTMLParser):
    """Options of the semester select. Script bodies never reach handle_starttag."""

    def __init__(self):
        super().__init__()
        self.inside = False
        self.options = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "select":
            self.inside = attrs.get("id") in ("semesters", "allSemesters") or attrs.get("name") == "semesterId"
        elif tag == "option" and self.inside:
            self.options.append([attrs.get("value") or "", ""])

    def handle_endtag(self, tag):
        if tag == "select":
            self.inside = False

    def handle_data(self, data):
        if self.inside and self.options:
            self.options[-1][1] += data


def captcha_flag(html):
    """None when this is not the local sign-in page."""
    match = CAPTCHA_FLAG.search(html)
    if not match or "authc-local" not in html:
        return None
    return match[1].lower() not in ("", "null", "false", "undefined")


def period(label):
    label = " ".join(label.split())
    match = SEMESTER.fullmatch(label) or SEASON.fullmatch(label)
    if not match or int(match[2]) != int(match[1]) + 1:
        return None
    return int(match[1]), TERMS[match[3]]


def semesters(html):
    parser = Selects()
    parser.feed(html)
    parser.close()
    options = [(value.strip(), label) for value, label in parser.options if re.fullmatch(r"[0-9]+", value.strip())]
    if not options:
        raise ValueError
    return options


def semester_id(html, year, term):
    """None when the school does not list this term."""
    options = semesters(html)
    found = {value for value, label in options if period(label) == (year, term)}
    if len(found) > 1:
        raise ValueError
    if not found and any(period(label) is None for _, label in options):
        raise ValueError
    return found.pop() if found else None


def number(html, *names):
    """The one numeric value that the page script or a hidden input gives to a name."""
    for name in names:
        values = set(re.findall(rf"\b{name}\b['\"]?\s*\]?\s*[:=]\s*['\"]?([1-9][0-9]*)\b", html))
        for tag in re.findall(rf"<input\b[^>]*\b(?:id|name)=['\"]{name}['\"][^>]*>", html):
            values.update(re.findall(r"\bvalue=['\"]([1-9][0-9]*)['\"]", tag))
        if len(values) > 1:
            raise ValueError
        if values:
            return int(values.pop())
    return None


def path_number(path):
    match = re.search(r"/(?:info|semester-index)/([1-9][0-9]*)$", path)
    return int(match[1]) if match else None
