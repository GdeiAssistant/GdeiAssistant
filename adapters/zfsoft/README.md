# Experimental ZFSoft adapter

This internal HTTP service wraps [school-sdk](https://github.com/FarmerChillax/new-school-sdk)
1.9.0 for new-generation ZFSoft academic systems. **No live campus has been
verified.** Offline tests cover the adapter and synthetic SDK responses.
The SDK owns login and upstream parsing.

ZFSoft schools can opt into student grades and timetables.
The Java gateway caches cookies and cohort in encrypted Redis storage
for up to ten minutes per login session. It does not cache academic
responses.

## Configuration

Set these variables before starting the service. Restart it after changes.

| Variable | Meaning |
| --- | --- |
| `ZFSOFT_ADAPTER_TOKEN` | Protected shared secret of at least 32 characters. |
| `ZFSOFT_ALLOWED_HOSTS` | Exact DNS names separated by commas. Empty denies all. Names allow ports 80 and 443. `host:port` allows only that pair. |
| `ZFSOFT_TIMEOUT_SECONDS` | Positive finite deadline including queue time, default 15 seconds. |

To enable a school, verify its academic system's origin, add its DNS name to
the allowlist and configure the caller to send that same school on each
request. For example, `campus.example.invalid,campus.example.invalid:8443`
allows ports 80, 443 and 8443 for the synthetic school. Prefer HTTPS.

IP literals, wildcards and cross-origin redirects are rejected. Only enroll
trusted DNS names. Keep the adapter on a private network with protected
transport and restrict outbound access to the intended school systems.

The school object requires `host`, `port` and `ssl`. Omit `captcha_type` for
ordinary login. Use `captcha` for the SDK's slider mode. Image captcha
(`kap` or `kaptcha`) returns `CAPTCHA_UNSUPPORTED` on login. No PyTorch
extra is installed.

Omit `path_prefix` for a root installation. For a system mounted at
`/jwglxt`, set `path_prefix` to `/jwglxt` on every request. This prefixes
all SDK endpoints, including login, public key, captcha, profile, grades
and timetable.

Use an absolute path of one to four nonempty segments with
ASCII letters, digits or `._~-`. Dot segments (`.` or `..`), trailing slashes,
escapes, queries and fragments return `INVALID_REQUEST`.

An explicit `login_url_path` takes precedence for the login page only.
Supply the entire absolute path, including the prefix if needed. For example,
`/custom/login` stays `/custom/login` even with `path_prefix: /jwglxt`.
Use plain ASCII segments without dot segments, escapes, query or fragment.
Same-origin redirects may leave the prefix.

### Java gateway

The gateway is disabled for ZFSoft by default. Set the following in protected
server configuration. An explicit schools map replaces the built-in catalogue.
Keep the enabled `gdei` entry and include `demo` if needed.

```yaml
campus:
  adapters:
    zfsoft:
      base-url: ${ZFSOFT_ADAPTER_BASE_URL}
      token: ${ZFSOFT_ADAPTER_TOKEN}
  schools:
    gdei:
      name: GDEI
      auth: gdei-cas
      enabled: true
      capabilities: [academic, card]
    west:
      name: West
      auth: zfsoft
      enabled: true
      capabilities: [academic]
      zfsoft:
        host: ${WEST_ZFSOFT_HOST}
```

Use the adapter base URL without `/v1/session`. The call deadline
(`timeout-ms`) defaults to 20000 milliseconds. School connections default to TLS and port 443, or port 80 when
`ssl` is false. Optional `path-prefix`, `captcha-type` and `login-url-path` map to
the adapter options above. Even disabled ZFSoft entries require valid configuration.

The property reference and startup checks are also in
[`docs/environment-matrix.md`](../../docs/environment-matrix.md#多学校与正方适配器).

Before enabling a school, verify profile identity, transport protection and
credential encryption. The gateway requires active AES field encryption.
Only an explicit `academic` capability enables grades and timetables.
Other capabilities are ignored and omitted from the catalogue. Without
`academic`, students can only sign in.

Changing the authentication type, scheme, host, port, path prefix, login path
or captcha type requires students to sign in again. A failed session refresh is shared
for up to three times the configured call timeout plus ten seconds.

## Run

From the repository root, use Python 3.12 in a virtual environment with Git
available for the pinned SDK dependency.

```sh
python -m pip install -r adapters/zfsoft/requirements.txt
python -m uvicorn adapters.zfsoft.app.main:create_app --factory --no-access-log
```

Alternatively, build with `docker build -t zfsoft-adapter adapters/zfsoft`.
Run the image with the environment above and expose port 8000 only to trusted
callers. Disable request and response logging at any proxy. The service logs
a short username hash for login requests. Treat it as sensitive.

Each request gets a fresh SDK process and HTTP session. Up to four run
concurrently per server process. The adapter passes credentials through
memory pipes, limits SDK verification to one attempt, terminates overdue
calls and persists no user state.

## Contract

See [OpenAPI](contract/openapi.json) and the [paired JSON examples](contract/).
All POSTs require `Content-Type: application/json` and `X-Adapter-Token`.

| Method and path | Result |
| --- | --- |
| `GET /healthz` | Status and installed SDK version, without authentication or an upstream call |
| `POST /v1/session` | Verified `canonical_username` with opaque `cookies` and nullable `cohort_year` |
| `POST /v1/grades` | Requested year and term with normalized grades |
| `POST /v1/schedule` | Requested year and term with the student's courses |

After login the adapter reads the authenticated profile. Its student number
must contain 4–20 ASCII letters or digits and match the submitted username
exactly after trimming both values. Missing, malformed or mismatched numbers
return `INVALID_CREDENTIALS` without cookies.

The profile grade approximates enrolment year. Only four ASCII digits
within the last 20 years through the current year qualify. Otherwise
`cohort_year` is null and grades are unavailable. The gateway assumes an
August academic year start and a February term change in campus time.
The gateway returns all courses (week zero) when the client omits the week.

Use a four-digit academic start year and term 1, 2 or 3. Grade `score` keeps
the original result text, including qualitative marks. Each grade carries the requested term.
The SDK list preserves all entries with the same course name.

Schedule sections are inclusive and weeks come
from the SDK. Missing values are null. The SDK's default timetable covers
sections 1 through 10. Unmappable responses return `UPSTREAM_CHANGED`.

Errors contain `error_code` and a fixed `message`. Distinguish a rejected
adapter token from invalid credentials or an expired session by code.
Read calls use cookies only and never attempt password login. Keep cookies
private and scoped to the originating user and school.

## Offline tests

From the repository root with dependencies installed, run the following.

```sh
python -m pytest adapters/zfsoft -q
```

The suite checks the JSON examples and compares the committed OpenAPI file
with the factory output. To regenerate it with the pinned dependencies, run
the following from the repository root with the adapter token configured.

```sh
python -c 'import json; from adapters.zfsoft.app.main import create_app; print(json.dumps(create_app().openapi(), ensure_ascii=False, indent=2))' > adapters/zfsoft/contract/openapi.json
```

## Licence

school-sdk is distributed under the MIT licence. See the
[upstream licence](https://github.com/FarmerChillax/new-school-sdk/blob/master/LICENSE)
and [third-party notices](../../THIRD_PARTY_NOTICES.md).
