# EXPERIMENTAL Supwisdom adapter

**EXPERIMENTAL — never tested with a student account.** Only the anonymous
sign-in page check has run against live systems. This internal Python service
targets student accounts on the newer Supwisdom (树维) student site. The backend
routes `auth: supwisdom` schools to it.

It covers installations whose own page accepts the password, usually below
`/student`. Schools that only allow their central sign-in service (CAS) are not
supported, and neither is the older `/eams/` generation.

## Run

Use Python 3.12. From the repository root, install the pinned dependencies in a
virtual environment and set the variables below before starting.

```sh
python -m pip install -r adapters/supwisdom/requirements.txt
python -m uvicorn adapters.supwisdom.app.main:create_app --factory --no-access-log
```

From `adapters/supwisdom/`, run `docker build -f Dockerfile -t supwisdom-adapter ..`.

| Variable | Meaning |
| --- | --- |
| `SUPWISDOM_ADAPTER_TOKEN` | Secret, 32+ characters |
| `SUPWISDOM_HOST_POLICY` | `exact` (default) or `edu-cn` |
| `SUPWISDOM_ALLOWED_HOSTS` | Comma-separated DNS allowlist for `exact` |
| `SUPWISDOM_EXTRA_PORTS` | `edu-cn` only, comma-separated `host:port` pairs |
| `SUPWISDOM_TIMEOUT_SECONDS` | 15 seconds including queueing by default |

The HTTP contract, host rules, rate limits, size limits, error codes and privacy
rules are the shared ones described in the [QiangZhi README](../qiangzhi/README.md).
See the [schema](contract/openapi.json) and [JSON examples](contract/).
There is no `login_variant`.

## Sign-in

`path_prefix` is the context path of the student site. It defaults to `/student`;
some schools use another one, such as `/integration`.

1. GET `<prefix>/login`. The page must be the local sign-in page. A page that already asks for a captcha returns `CAPTCHA_UNSUPPORTED`.
2. GET `<prefix>/login-salt`.
3. POST `<prefix>/login` as JSON with the SHA-1 digest of `salt-password`, as the school's page does.
4. GET `<prefix>/for-std/course-table`. Only student accounts have this page.

The digest does not protect the password on a plain HTTP connection. The canonical
username is the trimmed submitted account (4–20 ASCII letters or digits), and
`cohort_year` is always null. A refusal returns `INVALID_CREDENTIALS`, including
accounts that must change their password at the school first.

## Terms, timetable and grades

The semester comes from the page's own list. `2025-2026-1`, `2025-2026学年第一学期`
and `2025-2026 秋季学期` all mean year 2025, term 1. A term the school does not list
gives an empty result. An unreadable list returns `UPSTREAM_CHANGED`.

- Timetable: pages that name a `stdPersonId` use `get-data`, `timetable-layout` and `datum`. Others use `print-data`, first without and then with the student number.
- Grades: `for-std/grade/sheet/info/<student>`. Unpublished and ungraded rows are left out.
- An unknown row fails the whole response instead of returning a partial one.

## Evidence and offline tests

The sign-in steps follow the public sign-in script that the schools serve. The
timetable formats follow the MIT-licensed 拾光课程表 `shiguang_warehouse` scripts.
The MIT-licensed `HfutOpenApi` confirms the salt and grade paths. The grade fields
come from public endpoint notes and are the least certain part.

```sh
python -m pytest adapters/supwisdom -q
```
