"""Map the school's JSON to the shared contract."""

import math
import re

from adapters.common.models import Course, Grade


LIMIT = 2048
UNGRADED = {"", "-", "--"}


def text(value):
    if isinstance(value, dict):
        value = value.get("nameZh")
    if isinstance(value, bool) or not isinstance(value, (str, int, float)):
        return None
    return " ".join(str(value).split()) or None


def decimal(value):
    try:
        result = float(text(value))
    except (TypeError, ValueError):
        return None
    return result if math.isfinite(result) else None


def rows(value):
    if not isinstance(value, list) or len(value) > LIMIT or not all(isinstance(item, dict) for item in value):
        raise ValueError
    return value


def grades(data, semester, term):
    block = data["semesterId2studentGrades"]
    if not isinstance(block, dict) or block.keys() - {semester}:
        raise ValueError
    result = []
    for item in rows(block.get(semester, [])):
        score = text(item.get("gaGrade"))
        # The school hides unpublished grades from students, so do the same.
        if item.get("published") is False or score is None or score in UNGRADED:
            continue
        course = item.get("course") or {}
        name = text(course) or text(item.get("lessonNameZh"))
        if name is None:
            raise ValueError
        result.append(Grade(
            course_id=text(course.get("code")), course_name=name, score=score, term=term,
            credit=decimal(course.get("credits")), grade_point=decimal(item.get("gp")),
            course_type=text(item.get("courseType")) or text(course.get("courseType")),
        ))
    return result


def place(*parts):
    return " ".join(filter(None, map(text, parts))) or None


def names(values):
    cleaned = (re.sub(r"\s*[(（]\d+[)）]$", "", text(value) or "") for value in values)
    return "、".join(sorted(set(filter(None, cleaned)))) or None


def section(first, last):
    if type(first) is not int or type(last) is not int or not 1 <= first <= last <= 30:
        raise ValueError
    return {"start_section": first, "section_count": last - first + 1}


def printed(data):
    tables = data.get("studentTableVms")
    if tables is None:
        tables = [data["studentTableVm"]]
    result = []
    for table in rows(tables):
        for item in rows(table["activities"]):
            weeks = sorted(set(item["weekIndexes"]))
            name = text(item.get("courseName"))
            if not weeks or name is None:
                raise ValueError
            teachers = item.get("teachers") or []
            result.append(Course(
                name=name, teacher=names(teachers if isinstance(teachers, list) else [teachers]),
                location=place(item.get("campus"), item.get("room")), weekday=item["weekday"],
                **section(item["startUnit"], item["endUnit"]), weeks=weeks,
            ))
    return result


def clock(value):
    digits = str(value).replace(":", "")
    if isinstance(value, bool) or not re.fullmatch(r"[0-9]{1,6}", digits):
        raise ValueError
    return int(digits[:4])


def sections(layout, start, end):
    inside = [unit["indexNo"] for unit in layout
              if start <= clock(unit["startTime"]) and clock(unit["endTime"]) <= end]
    if not inside:
        raise ValueError
    return section(min(inside), max(inside))


def published(index):
    flags = index.get("lessonId2Flag") or {}
    return [lesson for lesson in index["lessonIds"] if flags.get(str(lesson), "publish") == "publish"]


def scheduled(datum, layout):
    lessons = {item["id"]: item for item in rows(datum["lessonList"])}
    # One entry per week and teacher. Join the teachers first, then the weeks.
    meetings = {}
    for item in datum["scheduleList"]:
        key = (item["lessonId"], item["weekday"], clock(item["startTime"]), clock(item["endTime"]))
        teachers, rooms = meetings.setdefault((*key, item["weekIndex"]), (set(), set()))
        teachers.add(text(item.get("personName")) or "")
        rooms.add(text(item.get("room")) or text(item.get("customPlace")) or "")
    merged = {}
    for (lesson, weekday, start, end, week), (teachers, rooms) in meetings.items():
        teacher = names(teachers) or names(
            person.get("name") for person in lessons[lesson].get("teacherAssignmentList") or [])
        merged.setdefault((lesson, weekday, start, end, teacher, "、".join(sorted(filter(None, rooms))) or None), set()).add(week)
    if len(merged) > LIMIT:
        raise ValueError
    result = []
    for (lesson, weekday, start, end, teacher, room), weeks in merged.items():
        name = text(lessons[lesson].get("courseName")) or text(lessons[lesson].get("course"))
        if name is None:
            raise ValueError
        result.append(Course(name=name, teacher=teacher, location=room, weekday=weekday,
                             **sections(layout, start, end), weeks=sorted(weeks)))
    return result
