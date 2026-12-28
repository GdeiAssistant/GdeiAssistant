from typing import Literal

from adapters.common import models as common
from adapters.common.models import Course, Grade, Grades, Schedule, Session

__all__ = ["Course", "Grade", "Grades", "Login", "Probe", "Query", "Schedule", "School", "Session"]


class School(common.School):
    login_variant: Literal["encoded", "sess"] = "encoded"


class Probe(common.Probe):
    school: School


class Login(common.Login):
    school: School


class Query(common.Query):
    school: School
