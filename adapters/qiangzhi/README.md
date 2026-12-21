# EXPERIMENTAL QiangZhi adapter

**EXPERIMENTAL — not verified against any live system.** This applies to
both login variants, all page formats and the deployment instructions.
This internal Python service targets student accounts on QiangZhi (强智)
`jsxsd` installations. Java integration is pending.

## Run

Use Python 3.12. From the repository root, install the pinned dependencies
in a virtual environment and set the variables below before starting.

```sh
python -m pip install -r adapters/qiangzhi/requirements.txt
python -m uvicorn adapters.qiangzhi.app.main:create_app --factory --no-access-log
```

The [Dockerfile](Dockerfile) uses `adapters/qiangzhi/` as the build context
and serves port 8000 as an unprivileged user.

| Variable | Meaning |
| --- | --- |
| `QIANGZHI_ADAPTER_TOKEN` | Secret, 32+ characters |
| `QIANGZHI_ALLOWED_HOSTS` | Comma-separated DNS allowlist |
| `QIANGZHI_TIMEOUT_SECONDS` | 15 seconds including queueing by default |

Keep the service private. Use protected transport on both hops. Enroll only
trusted school origins and limit outbound access to those schools. An empty allowlist denies all.

Each exact `host` allows ports 80 and 443. Use `host:port` for one port.
A sample allowlist is `campus.example.invalid,campus.example.invalid:8443`. IP literals
and wildcards are rejected.

Each redirect must preserve scheme, DNS name
and effective port. Up to five redirects may leave the path prefix.

Each request gets a fresh worker and HTTP client. Four workers can run per
server process. The parent terminates overdue workers. Credentials and results
travel through pipes.

Access logging is disabled in the commands above.
Disable body and header logging at proxies as well. The adapter persists no
session state.

Callers must keep cookies private and bind them to the user and original
school configuration.

## HTTP contract

See the [schema](contract/openapi.json) and [JSON examples](contract/).
POST requests require `Content-Type: application/json` and one
`X-Adapter-Token` header. The adapter authenticates before reading JSON.

| Endpoint | Request | Success |
| --- | --- | --- |
| `GET /healthz` | None | `status`, `sdk` |
| `POST /v1/session` | `school`, `username`, `password` | Session fields below |
| `POST /v1/schedule` | `school`, `cookies`, `year`, `term` | `year`, `term`, `courses` |
| `POST /v1/grades` | Same as schedule | `year`, `term`, `grades` |

Health checks are public and return the implementation version in `sdk`
without contacting a school. Sessions return `canonical_username`, opaque
`cookies` and `cohort_year`.

The school requires `host`, `port` and `ssl`. Use `ssl: true` for HTTPS.
Setting it to false exposes credentials and cookies in transit.

Optional `path_prefix` precedes all fixed paths below. Use one to four absolute path
segments such as `/portal`, with ASCII letters, digits or `._~-`. Exclude
empty segments, dot segments, escapes, queries and fragments.

Optional `login_url_path` replaces the initial GET path in full, including any
prefix. It accepts an absolute path on the same origin.

Requests are limited to 64 KiB. Each upstream page and the normalized
result are limited to 2 MiB each. The client requests identity encoding
and rejects compressed responses. Supported character sets are UTF-8
(default) and explicitly declared GB2312, GBK or GB18030.

Errors use fixed `error_code` and `message` values. Invalid tokens, explicit
credential rejection and expired sessions have distinct codes under HTTP 401.

School policy failures return 403, invalid inputs including oversized requests
return 422, and captchas return 501. Timeouts and transport failures return
`UPSTREAM_UNAVAILABLE` (502).

Unknown, inconsistent or oversized pages return `UPSTREAM_CHANGED` (502).

## Login assumptions

Set `school.login_variant` for the installation. The adapter obtains the
login page, checks for a login form and submits one URL-encoded form field
named `encoded`. It never tries the other variant on failure.

- `encoded` (default) loads `/jsxsd/` and posts to `/jsxsd/xk/LoginToXk`.
- Encode the UTF-8 username and password separately with padded standard Base64 and join them with literal `%%%`.

For `sess`, keep the same session throughout.

1. Load `/` and send an empty POST to `/Logon.do?method=logon&flag=sess` for `scode#sxh`.
2. After each of the first 20 characters of `username%%%password`, insert the next N characters of `scode`.
3. Take N from the corresponding decimal digit of `sxh`. Append the remaining input unchanged.
4. POST to `/Logon.do?method=logon`. Invalid keys and non-BMP input fail closed.

Neither representation protects credentials in transit. Omit `captcha_type`.
Configured `captcha`, `kap`, `kaptcha` and recognized image challenges return
`CAPTCHA_UNSUPPORTED`. No solver is included.

Success requires cookies and a positive student page signal, such as a student
main frame or a timetable link together with a logout action. An explicit `xh`
input must agree with the submitted account.

The canonical username is the
trimmed submitted account (4–20 ASCII letters or digits). There is no separate
profile lookup. `cohort_year` is always null.

A caller that requires an enrolment year for grades will need a separate
source. Only clear credential errors return `INVALID_CREDENTIALS`. Ambiguous
login pages fail closed. Academic calls use cookies alone and never submit
passwords.

## Terms and page formats

Supply a four-digit academic start year and a term from 1 through 3.
The semester identifier is `year-(year + 1)-term`, so 2024 and 1 become
`2024-2025-1`. The adapter checks returned term markers when present.

### Schedule

POST `xnxq01id` and a blank week selector `zc` to `/jsxsd/xskb/xskb_list.do`.
The parser reads Chinese weekday headers and expands merged cells.

- Supported layouts include `#kbtable`, `#timetable` detail blocks and `.qz-weeklyTable` lists and tooltips.
- Week formats include `1-8,10(周)[01-02节]`, `1-15周(单)` and `2-16(双)`.
- A contiguous row range supplies missing sections. Explicit course sections must fit within it.
- Each course has `name`, nullable `teacher` and `location`, `weekday` (Monday 1) and sorted positive `weeks`.
- `start_section` and `section_count` describe one continuous interval including both endpoints.

### Grades

POST the semester identifier as `kksj` to `/jsxsd/kscj/cjcx_list`.
The parser reads Chinese column names in `#dataTable`.

- Each grade has `course_id`, `course_name`, `credit`, `score`, `grade_point`, `course_type` and `term`.
- Scores retain the original text, including 优秀 and 合格. Repeated course names are preserved.
- Each field must match at most one column. A score requires exactly one of 成绩, 总评成绩 or 最终成绩.
- Pagination controls, page links and page counters cause the entire response to fail.

### Limits

An unrecognized row or course fails the response. Explicit empty grade
markers are supported. The parser bounds the timetable grid at 64 rows by
16 columns and each result at 2,048 entries.

Empty timetables, JavaScript rendering, single-week dashboard fragments, SSO and custom hidden login
fields are outside the supported formats.

## Evidence and offline tests

The MIT-licensed **拾光课程表 shiguang_warehouse** community import scripts in
`resources/` informed the timetable formats and synthetic fixtures. The
scripts also show student frame paths and a `/Logon.do?method=logon` form
action.

The Python implementation was written independently. The credential
formulas follow the supplied protocol description.

The local scripts did not independently confirm the credential encoding,
session key exchange or grade form. Verify those assumptions before
deployment.

With dependencies installed, run the offline suite from the repository root.

```sh
python -m pytest adapters/qiangzhi -q
```

The suite checks the schema and examples, runs synthetic HTML through an
in-memory HTTP transport and exercises worker cancellation without contacting
a school.
