from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, PositiveInt


class RequestBody(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class School(RequestBody):
    host: str = Field(min_length=1)
    port: int = Field(ge=1, le=65535)
    ssl: bool
    login_variant: Literal["encoded", "sess"] = "encoded"
    captcha_type: Literal["captcha", "kap", "kaptcha"] | None = None
    login_url_path: str | None = None
    path_prefix: str | None = None


NonBlank = Annotated[str, Field(pattern=r"\S", repr=False)]


class Probe(RequestBody):
    school: School


class Login(RequestBody):
    school: School
    username: NonBlank
    password: NonBlank


class Period(BaseModel):
    year: int = Field(ge=1000, le=9999)
    term: int = Field(ge=1, le=3)


class Query(Period, RequestBody):
    school: School
    cookies: NonBlank


class Health(BaseModel):
    status: Literal["ok"]
    sdk: str


class Session(BaseModel):
    cohort_year: int | None = None
    canonical_username: str = Field(pattern=r"^[A-Za-z0-9]{4,20}$", repr=False)
    cookies: NonBlank


class Grade(BaseModel):
    course_id: str | None
    course_name: str | None
    credit: float | None = Field(allow_inf_nan=False)
    score: str | None
    grade_point: float | None = Field(allow_inf_nan=False)
    course_type: str | None
    term: int = Field(ge=1, le=3)


class Grades(Period):
    grades: list[Grade]


class Course(BaseModel):
    model_config = ConfigDict(strict=True)

    name: str | None
    teacher: str | None
    location: str | None
    weekday: Annotated[int, Field(ge=1, le=7)] | None
    start_section: PositiveInt | None
    section_count: PositiveInt | None
    weeks: list[PositiveInt] | None


class Schedule(Period):
    courses: list[Course]
