import re

from .models import Grade
from .page import normalized, rows


COLUMNS = {
    "course_id": ("课程编号", "课程代码", "课程号"),
    "course_name": ("课程名称", "课程名"),
    "score": ("成绩", "总评成绩", "最终成绩"),
    "credit": ("学分",),
    "grade_point": ("绩点", "课程绩点"),
    "course_type": ("课程性质", "课程属性", "课程类别"),
    "semester": ("开课学期", "学年学期", "学期"),
}


def columns(header):
    labels = [normalized(cell.text()) for cell in header]
    result = {}
    for field, aliases in COLUMNS.items():
        matches = [i for i, label in enumerate(labels) if label in aliases]
        if len(matches) > 1:
            raise ValueError
        if matches:
            result[field] = matches[0]
    if not {"course_name", "score"} <= result.keys():
        raise ValueError
    return result


def grade(cells, indexes, semester, term):
    fields = {key: cells[i].text() or None for key, i in indexes.items()}
    if fields.pop("semester", semester) != semester or not fields["course_name"] or not fields["score"]:
        raise ValueError
    return Grade(term=term, **{key: fields.get(key) for key in COLUMNS if key != "semester"})


PAGE_COUNTER = re.compile(
    r"(?:第|共)\s*\d+\s*页|\bpage\s*:?\s*\d+|页码\s*[:：]?\s*\d+"
    r"|(?<!\d)\d+\s*(?:/|of)\s*\d+(?=\s|页|$)",
    re.I,
)
PAGE_LINK = re.compile(r"[?&](?:page(?:no|num|number|index)?|currentpage|p)=\d+", re.I)


def paginated(page, table):
    if PAGE_COUNTER.search(page.text()):
        return True
    # Numeric scores and course codes can themselves be links.
    data_links = set(table.nodes("a"))
    for node in page.nodes():
        rel = (node.attrs.get("rel") or "").lower().split()
        if {"next", "prev", "previous", "first", "last"}.intersection(rel):
            return True
        markers = node.classes | {node.attrs.get("id"), node.attrs.get("name")}
        if markers & {"pagination", "pager", "pagebar", "pageNo", "pageNum", "totalPages"}:
            return True
        if node.tag not in {"a", "button", "link"}:
            continue
        label = normalized(node.text()).lower()
        if label in {"下一页", "下页", "末页", "上一页", "上页", "首页", "next", "previous", "prev"}:
            return True
        if PAGE_LINK.search(node.attrs.get("href") or "") or (label.isdecimal() and node not in data_links):
            return True
    return False


def grades(page, semester, term):
    table, = (node for node in page.nodes("table") if node.attrs.get("id") == "dataTable")
    if paginated(page, table):
        raise ValueError
    header, *records = rows(table)
    indexes = columns(header)
    if len(records) == 1 and len(records[0]) == 1:
        if normalized(records[0][0].text()) in {"暂无数据", "无数据", "未查询到数据", "暂无成绩"}:
            return []
    if not records or len(records) > 2048:
        raise ValueError
    result = []
    for cells in records:
        if len(cells) != len(header):
            raise ValueError
        result.append(grade(cells, indexes, semester, term))
    return result
