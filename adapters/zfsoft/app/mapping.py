import math
import re

from .models import Course, Grade, Grades, Query, Schedule


def number(value):
    if value is None or value == "":
        return None
    if isinstance(value, bool) or not math.isfinite(result := float(value)):
        raise ValueError
    return result


def grade(row: dict) -> Grade:
    if not isinstance(row, dict) or not row.keys() & {"course_name", "course_code", "exam_result"}:
        raise ValueError
    score = row.get("exam_result")
    if type(score) in (int, float):
        number(score)
        score = str(score)
    return Grade(
        course_id=row.get("course_code"),
        course_name=row.get("course_name"),
        credit=number(row.get("credit")),
        score=score,
        grade_point=number(row.get("grade_point")),
        course_type=row.get("course_nature"),
        term=None,  # The SDK exposes the term on the query only.
    )


def grades(query: Query, raw: dict) -> Grades:
    if not isinstance(raw, dict):
        raise ValueError
    return Grades(year=query.year, term=query.term, grades=[grade(row) for row in raw.values()])


def course(row: dict) -> Course:
    if not isinstance(row, dict) or not row.keys() & {"course", "section", "week_day"}:
        raise ValueError
    start = count = None
    section = row.get("section")
    if section is not None:
        if not re.fullmatch(r"[0-9]+(-[0-9]+)?", section):
            raise ValueError
        first, _, last = section.partition("-")
        start = int(first)
        count = int(last or first) - start + 1
    day = row.get("week_day")
    if isinstance(day, str) and day.isdecimal():
        day = int(day)
    name, place = row.get("course"), row.get("place")
    return Course(
        name=None if name == "找不到课程名" else name,
        teacher=row.get("teacher"),
        location=None if place == "找不到上课地点" else place,
        weekday=day,
        start_section=start,
        section_count=count,
        weeks=row.get("weeks_arr"),
    )


def schedule(query: Query, raw: dict) -> Schedule:
    rows = raw["course_list"]
    if not isinstance(rows, list):
        raise ValueError
    return Schedule(year=query.year, term=query.term, courses=[course(row) for row in rows])
