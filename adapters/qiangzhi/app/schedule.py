import re

from .models import Course
from .page import normalized, rows


def sections(text):
    if not re.fullmatch(r"[0-9]{1,2}(?:[-,][0-9]{1,2})*", text):
        raise ValueError
    numbers = [int(n) for n in re.split("[-,]", text)]
    first, last = numbers[0], numbers[-1]
    if not first or last < first:
        raise ValueError
    if ("," in text or len(numbers) > 2) and numbers != list(range(first, last + 1)):
        raise ValueError
    return first, last


def weeks(text):
    match = re.fullmatch(r"第?([0-9,-]+)(?:\(周\)|周)?(?:\((单|双|全部)周?\)|([单双])周?)?周?", text)
    if not match or len(text) > 512:
        raise ValueError
    parity = {"单": 1, "双": 0}.get(match[2] or match[3])
    result = set()
    for item in match[1].split(","):
        if not re.fullmatch(r"[0-9]{1,2}(?:-[0-9]{1,2})?", item):
            raise ValueError
        first, last = sections(item)
        selected = {w for w in range(first, last + 1) if parity is None or w % 2 == parity}
        if not selected:
            raise ValueError
        result.update(selected)
    return sorted(result)


def timing(text, fallback):
    match = re.fullmatch(r"([^\[]+)(?:\[第?([0-9,-]+)节\])?", normalized(text))
    if not match or (not match[2] and not fallback):
        raise ValueError
    first, last = sections(match[2]) if match[2] else fallback
    if fallback and not (fallback[0] <= first <= last <= fallback[1]):
        raise ValueError
    return weeks(match[1]), first, last - first + 1


def row_sections(label):
    text = normalized(label.text())
    match = re.fullmatch(r"(?:第?([0-9,-]+)节?|[^()节]*\(([0-9,-]+)小节\))", text)
    if match:
        return sections(match[1] or match[2])
    if "节" in text and re.search(r"\d", text):
        raise ValueError
    return None


def place(matrix, row, col, cell):
    width = int(cell.attrs.get("colspan", "1"))
    depth = int(cell.attrs.get("rowspan", "1"))
    if not (0 < width <= 16 - col and 0 < depth <= 64 - row):
        raise ValueError
    for line in matrix[row:row + depth]:
        for index in range(col, col + width):
            if index in line:
                raise ValueError
            line[index] = cell
    return col + width


def grid(table):
    # Record each physical cell in every occupied slot, including header spans.
    matrix = [{} for _ in range(64)]
    height = 0
    for r, cells in enumerate(rows(table)):
        col = 0
        for cell in cells:
            while col in matrix[r]:
                col += 1
            col = place(matrix, r, col, cell)
        height += 1
    if not height or any(matrix[height:]):
        raise ValueError
    return matrix[:height]


def weekday(cell):
    match = re.match(r"^(?:星期|周)([一二三四五六日天])", normalized(cell.text()))
    if match:
        return "一二三四五六日".index(match[1].replace("天", "日")) + 1


def contains_course(cell):
    markers = {"kbcontent", "kbcontent1", "courselists-item", "qz-toolitiplists"}
    return any(node.classes & markers for node in cell.nodes())


def columns(matrix):
    for r, line in enumerate(matrix[:4]):
        if any(contains_course(cell) for cell in line.values()):
            raise ValueError
        days = {c: day for c, cell in line.items() if (day := weekday(cell))}
        if days:
            if len(days) != len(set(days.values())) or sorted(days) != list(range(min(days), len(line))):
                raise ValueError
            return r + 1, days
    raise ValueError


def placements(matrix, start, days):
    first_col = min(days)
    seen = set()
    for r, line in enumerate(matrix[start:], start):
        if set(line) != set(range(max(days) + 1)):
            raise ValueError
        if any(contains_course(line[c]) for c in range(first_col)):
            raise ValueError
        for c, day in days.items():
            cell = line[c]
            if (cell, day) in seen:
                continue
            seen.add((cell, day))
            span = int(cell.attrs.get("rowspan", "1"))
            labels = [row_sections(row[first_col - 1]) for row in matrix[r:r + span]] if first_col else []
            yield cell, day, combined_sections(labels)


def combined_sections(labels):
    if not any(labels):
        return None
    if not all(labels):
        raise ValueError
    for (_, end), (start, _) in zip(labels, labels[1:]):
        if start != end + 1:
            raise ValueError
    return labels[0][0], labels[-1][1]


FIELDS = {
    "课程名称": "name", "课程名": "name", "教师": "teacher", "老师": "teacher",
    "任课教师": "teacher", "周次(节次)": "time", "周次": "time", "时间": "time",
    "教室": "room", "地点": "room", "上课地点": "room",
}
AUXILIARY = {"课程编号", "教学楼", "通知单编号", "班级", "备注", "课程二维码", "学分"}


def tokens(node):
    for child in node.children:
        if isinstance(child, str):
            for part in re.split(r"([-—]{5,})", child):
                if part.strip():
                    yield ("separator" if re.fullmatch(r"[-—]{5,}", part) else "", part.strip())
        elif child.tag == "hr":
            yield "separator", ""
        elif title := child.attrs.get("title"):
            yield normalized(title), child.text()
        elif "item-box" not in child.classes:
            yield from tokens(child)


def blocks(node):
    block = []
    for key, value in tokens(node):
        if key == "separator":
            if block:
                yield block
            block = []
        else:
            block.append((key, value))
    if block:
        yield block


def plain_fields(block):
    # Course, optional teacher, timing, optional room on separate lines.
    values = [value for _, value in block]
    index, = (i for i, text in enumerate(values) if re.match(r"^第?[0-9].*周", text))
    if index not in (1, 2) or len(values) > index + 2:
        raise ValueError
    return {"name": values[0], "teacher": values[1] if index == 2 else None,
            "time": values[index], "room": values[-1] if len(values) > index + 1 else None}


def fields(block):
    if not any(key for key, _ in block):
        return plain_fields(block)
    result = {}
    for key, value in block:
        if key in AUXILIARY:
            continue
        field = FIELDS[key] if key else "name"
        if field in result:
            raise ValueError
        result[field] = re.sub(r"^(?:任课教师|老师|教师|地点|教室|时间)\s*[:：]\s*", "", value)
    return result


def weekly_items(cell):
    tips = list(cell.nodes("li", "qz-toolitiplists"))
    items = list(cell.nodes("li", "courselists-item"))
    if tips and items:
        titles = [n.text() for n in cell.nodes(css="qz-hasCourse-title")]
        details = [n.text() for n in cell.nodes(css="qz-tooltipContent-title")]
        if len(items) != len(tips) or titles != details:
            raise ValueError
    for item in tips or items:
        title, = item.nodes(css="qz-tooltipContent-title" if tips else "qz-hasCourse-title")
        details = item.nodes(css="qz-tooltipContent-detailitem" if tips else "qz-hasCourse-abbrinfo")
        block = [("课程名称", title.text())]
        for detail in details:
            for part in re.split("[;；]", detail.text()):
                if part.strip():
                    key, value = re.split("[:：]", part, maxsplit=1)
                    block.append((key.strip(), value.strip()))
        yield fields(block)


def check_content(node, recognized):
    # A new sibling layout must not disappear beside a successfully parsed course.
    for child in node.children:
        if isinstance(child, str):
            raise ValueError
        if child.classes.isdisjoint(recognized):
            check_content(child, recognized)


def detail_entries(nodes):
    for node in nodes:
        for block in blocks(node):
            yield fields(block)


def entries(cell):
    primary = list(cell.nodes(css="kbcontent"))
    secondary = list(cell.nodes(css="kbcontent1"))
    if not primary and not secondary:
        check_content(cell, {"qz-toolitiplists", "courselists-item"})
        yield from weekly_items(cell)
        return
    check_content(cell, {"kbcontent", "kbcontent1", "item-box"})
    names = set()
    for entry in detail_entries(primary):
        names.add(entry["name"])
        yield entry
    for node in secondary:
        style = (node.attrs.get("style") or "").replace(" ", "").lower()
        # Some pages repeat just the course title in a hidden summary.
        if "display:none" in style and node.text() in names:
            continue
        yield from detail_entries([node])


def courses(cell, day, fallback):
    found = False
    for entry in entries(cell):
        if not entry["name"]:
            raise ValueError
        week_list, first, count = timing(entry["time"], fallback)
        found = True
        room = entry.get("room")
        yield Course(name=entry["name"], weekday=day, teacher=entry.get("teacher") or None,
                     location=None if room in {"", "()", "待定"} else room, weeks=week_list,
                     start_section=first, section_count=count)
    if not found and cell.text():
        raise ValueError


def schedule(page):
    table, = (t for t in page.nodes("table") if t.attrs.get("id") in {"kbtable", "timetable"}
              or "qz-weeklyTable" in t.classes)
    matrix = grid(table)
    start, days = columns(matrix)
    result = {}
    for cell, day, fallback in placements(matrix, start, days):
        for course in courses(cell, day, fallback):
            result[course.model_dump_json()] = course
            if len(result) > 2048:
                raise ValueError
    if not result:
        raise ValueError
    return list(result.values())
