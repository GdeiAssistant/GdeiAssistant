"""Small, bounded HTML tree for the student pages."""

import re
from html.parser import HTMLParser


class Node:
    def __init__(self, tag, attrs=()):
        self.tag = tag
        self.attrs = dict(attrs)
        self.classes = set((self.attrs.get("class") or "").split())
        self.children = []

    def nodes(self, tag=None, css=None):
        for child in self.children:
            if isinstance(child, Node):
                if (tag is None or child.tag == tag) and (css is None or css in child.classes):
                    yield child
                yield from child.nodes(tag, css)

    def text(self):
        parts = (child if isinstance(child, str) else child.text() for child in self.children)
        return " ".join(" ".join(parts).split())


VOID = set("area base br col embed hr img input link meta param source track wbr".split())
IGNORE = {"script", "style", "template"}
OPTIONAL = {"td", "th", "tr", "tbody", "thead", "tfoot", "li", "p", "option", "colgroup"}


class PageParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.stack = [Node("document")]
        self.count = 0

    def handle_starttag(self, tag, attrs):
        self.count += 1
        if self.count > 50000 or len(self.stack) > 64:
            raise ValueError
        if tag == "tr" and self.stack[-1].tag in ("td", "th"):
            self.stack.pop()
        if tag in ("th", "td") and self.stack[-1].tag in ("td", "th"):
            self.stack.pop()
        if tag in OPTIONAL and tag == self.stack[-1].tag:
            self.stack.pop()
        node = Node(tag, attrs)
        if tag not in IGNORE and "kchConfig" not in node.classes:
            self.stack[-1].children.append(node)
        if tag not in VOID:
            self.stack.append(node)

    def handle_endtag(self, tag):
        for index in range(len(self.stack) - 1, 0, -1):
            if self.stack[index].tag == tag:
                del self.stack[index:]
                return
            if self.stack[index].tag == "table":
                raise ValueError

    def handle_data(self, data):
        if data.strip():
            self.stack[-1].children.append(data.strip())


def parse(html):
    parser = PageParser()
    parser.feed(html)
    parser.close()
    if any(node.tag in {"table", "script", "style"} for node in parser.stack):
        raise ValueError
    return parser.stack[0]


def rows(table):
    if next(table.nodes("table"), None):
        raise ValueError
    for tr in table.nodes("tr"):
        cells = [node for node in tr.children if isinstance(node, Node) and node.tag in ("td", "th")]
        if not cells or len(cells) > 64:
            raise ValueError
        yield cells


def check_term(page, term):
    for node in page.nodes():
        name = node.attrs.get("name") or node.attrs.get("id")
        if name not in ("xnxq01id", "kksj", "zc"):
            continue
        if node.tag == "select":
            options = list(node.nodes("option"))
            selected = [o for o in options if "selected" in o.attrs] or options[:1]
            node, = selected
        elif node.tag != "input":
            continue
        if node.attrs.get("value") != ("" if name == "zc" else term):
            raise ValueError


def normalized(value):
    return re.sub(r"\s+", "", value).translate(str.maketrans("（），、［］～~－—：", "(),,[]----:"))
