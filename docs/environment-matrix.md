# Environment Matrix

## Canonical profiles

GdeiAssistant 统一使用以下三套环境语义：

| Profile | 用途 | 典型入口 |
| --- | --- | --- |
| `development` | 本地开发、联调、快速调试 | `./gradlew bootRun`、`docker compose up -d` |
| `staging` | 测试环境、上线前验证、演示环境 | Azure App Service / 单独后端容器，数据库外置；也可继续使用 `docker compose -f docker-compose-staging.yml up -d` |
| `production` | 正式环境 | 推荐前后端与数据库拆开部署；也可继续使用 `docker compose -f docker-compose-prod.yml up -d` |

## Default URLs

| 环境 | 后端 API | 前端入口 |
| --- | --- | --- |
| `development` | `http://localhost:8080/api` | `http://localhost:5173` |
| `staging` | `https://gdeiassistant.azurewebsites.net/api` 或你的演示域名 | `https://gdeiassistant.pages.dev` 或你的演示前端域名；`VITE_APP_BASE_API` 指向演示后端 |
| `production` | `https://gdeiassistant.cn/api` 或正式域名 | 推荐独立部署，前端通过 `/api` 或绝对地址访问后端 |

## Security expectations

- `development` 默认允许 `ENCRYPT_ENABLE=false`（仅限本机联调；见 [SECURITY.md](../SECURITY.md) 风险说明）
- `staging` / `production` **必须**显式提供并启用：
  - `DB_PASSWORD`
  - `JWT_SECRET`
  - `CRON_SECRET`
  - `ENCRYPT_ENABLE=true` — 校园凭证等敏感字段加密，**禁止**在生产关闭
  - `ENCRYPT_PRIVATE_KEY`
  - `REDIS_SSL_ENABLED=true` — 连接外部 Redis 时启用 TLS

密钥的轮换周期、步骤和泄露处置见 [`key-rotation.md`](key-rotation.md)。

## Notes

- `staging` 用来验证上线前配置和 fail-fast 行为，因此 compose 配置与 `production` 保持一致的密钥要求。
- 当前仅 `production` 加载定时任务与生产专用 cron Bean；`staging` 默认不启动这些任务，避免测试环境误触真实后台任务。
- 演示后端可通过 `APP_DEMO_ACCOUNT_ENABLED`、`APP_DEMO_USERNAME` 和 `APP_DEMO_PASSWORD` 配置专用演示账号。该账号的成绩、课表、校园卡余额和消费流水使用合成数据，刷新课表和成绩会继续展示样例。演示账号无法获取校园登录会话或执行校园卡挂失。`production` 禁用演示账号。

<a id="多学校与正方适配器"></a>

## 多学校与正方、强智、树维适配器

默认只有 GDEI（和启用演示账号时的演示学校）。接入其他学校是可选附加能力，默认关闭。**这些功能没有在任何真实校园系统上验证过**，只有离线测试覆盖，配套 Android、iOS 客户端的相关导入界面也没有在真机上运行验证。启用前请核对教务系统身份和传输保护。

正方（`zfsoft`）、强智（`qiangzhi`）和树维（`supwisdom`）可单独或同时启用。下表的 `<kind>` 与学校的 `auth` 一致。复制示例后移除不用的学校和适配器配置。强智服务需单独部署，替换示例中的 `base-url`，并通过 `QIANGZHI_ADAPTER_TOKEN` 注入与服务一致的令牌。

独立部署两个适配器并从 Azure App Service 通过 HTTPS 调用，见[大陆适配器主机部署指南](../deploy/adapter-host/README.md)。

以下生产部署步骤以[正方适配器](../adapters/zfsoft/README.md)为例。

1. 在部署目录执行 `cp config/campus.example.yml config/campus.yml`，保留 `gdei`、`demo`，替换示例学校的 ID、名称和主机，保留 `experimental: true`。优先用 HTTPS，`ssl: false` 会使用明文 HTTP。保护该文件并确保后端容器用户（UID 1000）可读。
2. 在 `.env` 设置 `ZFSOFT_ADAPTER_TOKEN`（至少 32 个字符的随机令牌）、`ZFSOFT_ALLOWED_HOSTS`（与学校配置一致的精确主机名或主机名加端口，用英文逗号分隔），可选 `ZFSOFT_TIMEOUT_SECONDS`（默认 15 秒）。保持字段加密开启。
3. 执行 `docker compose -f docker-compose-prod.yml --profile zfsoft up -d --build`。后端只读挂载 `./config`，通过 `SPRING_CONFIG_ADDITIONAL_LOCATION=optional:file:/etc/gdei/campus.yml` 加载目录文件；文件缺失时沿用内置学校。修改文件后需重启后端。

托管平台（如 Azure App Service）没有挂载目录时，把同样的 `campus` 配置写成 JSON，放进后端的 `SPRING_APPLICATION_JSON` 应用设置，令牌仍写 `${ZFSOFT_ADAPTER_TOKEN}` 并单独设置该变量。适配器单独部署为 Python 应用：打包时保留 `adapters/common/` 与对应服务目录的 `adapters/` 层级，启动命令与该服务 `Dockerfile` 的 `CMD` 相同，`base-url` 填它的 HTTPS 地址；适配器必须只接受带令牌的请求，`ZFSOFT_ALLOWED_HOSTS` 只写已启用学校的主机。

`application.yml` 没有为下表属性定义环境变量占位符，只能通过 Spring Boot 外部化配置提供（受保护的配置文件、平台 Secret 注入的配置等）。适配器令牌属于凭据，不要写入仓库。

| 属性 | 默认值 | 说明与启动校验 |
| --- | --- | --- |
| `campus.directory.enabled` | `false` | 开启后从业务库读取学校目录，要求字段加密已启用 |
| `campus.directory.health-enabled` | `false` | 自动健康检查，须同时开启 `campus.directory.enabled` |
| `campus.directory.discovery-enabled` | `false` | 自动发现与学生建议，依赖目录、健康检查和至少一个适配器 |
| `campus.directory.warehouse-url` | `https://codeload.github.com/ShiGuangSchedule/shiguang_warehouse/zip/refs/heads/main` | 社区仓库 ZIP，仅 HTTPS，不跟随重定向，超时 60 秒 |
| `campus.directory.refresh-seconds` | `60` | 目录刷新间隔（秒），必须为正整数 |
| `campus.default-school` | `gdei` | 必须等于 `gdei`，否则启动失败 |
| `campus.schools.<id>` | 未设置 | 设置后整体替换内置目录，必须自行保留启用的 `gdei`，需要时保留 `demo`；`<id>` 为小写字母开头、2–8 位小写字母或数字 |
| `campus.schools.<id>.name` / `auth` / `enabled` / `capabilities` | 无 | `gdei` 的 `auth` 必须为 `gdei-cas`，`demo` 必须为 `demo`；适配器学校为 `zfsoft`、`qiangzhi` 或 `supwisdom`；未知 `auth` 或没有唯一匹配的认证提供者时启动失败 |
| `campus.schools.<id>.experimental` | `false` | 布尔值，仅控制实验性标记和登录失败提示，不影响认证或权限 |
| `campus.schools.<id>.<kind>.host` | 无 | 使用对应适配器时必填；即使 `enabled: false` 也要求配置有效 |
| `campus.schools.<id>.<kind>.port` | `ssl` 为 true 时 443，否则 80 | 范围 1–65535 |
| `campus.schools.<id>.<kind>.ssl` | `true` | 是否使用 TLS |
| `campus.schools.<id>.<kind>.path-prefix` | 无 | 所有 SDK 端点的绝对路径前缀，如 `/jwglxt`。限 1–4 个非空路径段，仅允许 ASCII 字母、数字和 `._~-`，禁止 `.`、`..` 段及末尾斜杠。显式设置的 `login-url-path` 单独覆盖登录页，不再拼接前缀 |
| `campus.schools.<id>.<kind>.captcha-type` / `login-url-path` | 无 | 原样转给适配器 |
| `campus.schools.<id>.qiangzhi.login-variant` | `encoded` | 仅限强智，可选 `encoded` 或 `sess` |
| `campus.adapters.<kind>.base-url` | 无 | 设置后才注册对应的认证与教务提供者；不含 `/v1/session` |
| `campus.adapters.<kind>.token` | 无 | 至少 32 个字符，须与对应适配器的令牌一致 |
| `campus.adapters.<kind>.timeout-ms` | `20000` | 必须为正数 |

- 使用适配器的学校都要求配置对应的地址和令牌，否则启动失败；地址为空、令牌不足 32 个字符或超时非正数同样失败。
- 适配器学校只有显式声明 `academic` 能力才开放成绩和学生课表；其他能力被忽略。没有 `academic` 时学生只能登录。
- 只要启用了适配器学校，字段加密必须已启用（`ENCRYPT_ENABLE=true` 且 `ENCRYPT_PRIVATE_KEY` 非空），否则启动失败。适配器会话 cookie 以加密形式缓存在 Redis，最长十分钟。
- 修改认证类型、协议、主机、端口、路径前缀、登录路径、登录方式或验证码类型后，学生需要重新登录。
- 适配器进程自己的变量见[正方](../adapters/zfsoft/README.md)、[强智](../adapters/qiangzhi/README.md)和[树维](../adapters/supwisdom/README.md)适配器文档。

### 可选数据库学校目录

在业务库执行 [学校目录升级脚本](../db-init/mysql/upgrade-2026-12-27-school-directory.sql) 后开启目录。仅加载 `campus_school` 中已启用且对应适配器已配置的有效行。主机必须是 `.edu.cn` 下的小写 ASCII 域名。适配器采用精确白名单时，还要放行对应主机和端口。目录学校按 ID 排在配置学校之后，均为实验性学校，只开放成绩和课表。

配置学校（含停用项）优先。同 ID、保留 ID（`gdei`、`demo`）或认证类型、主机、有效端口和路径前缀均相同的行会被忽略。端口为空时按协议取 443 或 80，路径前缀为空时唯一键按空串比较。

首次访问和间隔到期后的首次访问触发刷新，间隔从查询开始时计算。首次加载成功前，依赖目录的请求等待正在进行的查询。加载失败时，学校列表仍返回配置学校，依赖目录的登录和会话校验返回 HTTP 503，可稍后重试。已有快照时，刷新期间和刷新失败后继续使用上次成功的结果。

停用学校或变更连接在下一次成功刷新后生效。写入方停用学校时必须同时递增 `generation`，以免重新启用后尚未到期的旧会话恢复有效。

启用健康检查前，先执行[健康检查升级脚本](../db-init/mysql/upgrade-2026-12-28-school-health.sql)，并为使用的适配器设置对应的 `<KIND>_HOST_POLICY=edu-cn`（如 `ZFSOFT_HOST_POLICY`）。仅托管 `managed=1` 的目录学校，手工新增行默认不托管，配置学校不受影响。

每 10 分钟最多通过适配器匿名探测 4 所到期学校。通过即启用，连续 3 次确认失败后停用。学校连不上时会当场再测一所同类的正常学校，那所能连上才计入。适配器故障和白名单拒绝不计。

用户登录时学校页面无法识别，每 30 分钟最多计 1 次，成功登录清零，累计 3 次则停用 7 天后再探测。自动停用会使旧会话失效。要长期停用一所学校，需同时设 `enabled=0`、`managed=0` 并递增 `generation`。

启用发现前，执行[学校发现升级脚本](../db-init/mysql/upgrade-2026-12-29-school-discovery.sql)。每天 03:00 检查，首次或距上次成功同步超过 7 天时下载社区仓库。仅读取索引和适配器 YAML，每次最多新增 20 行。学生建议只接受仓库中校名唯一的注册域名，每 24 小时最多新增 20 行。目录共限 500 行。

两种来源都要求已配置对应适配器，使用 HTTP 或 HTTPS 默认端口，主机为小写 ASCII 的 `.edu.cn` 域名且首段含 `jw`、`jiaowu`、`eams` 或 `jxgl`。

正方识别 `/jwglxt` 及子路径或 `/xtgl/login_slogin.html`，强智识别 `/jsxsd` 及子路径，树维识别 `/student`、`/student/login` 或 `/<前缀>/for-std/` 下的地址。

新学校先停用，交由健康检查探测。已有安装和同名学校跳过，同名目录行已停用且探测失败至少 3 次时允许新地址。新地址启用期间，旧地址恢复也不会重新启用。

### 登录失败节流

| 属性 | 默认值 | 说明 |
| --- | --- | --- |
| `app.login-throttle.max-failures` | `5` | 窗口内允许的密码错误次数，必须为正数 |
| `app.login-throttle.window-seconds` | `900` | 窗口长度（秒），必须为正数 |

同样没有环境变量占位符。计数存 Redis；Redis 不可用时退回单进程内存窗口，多实例间不共享。错误码 `LOGIN_THROTTLED` 和 `SCHOOL_NOT_AVAILABLE` 见 [`api-conventions.md`](api-conventions.md#登录与学校)。

## 教学周与学期

课表默认打开后端计算的当前教学周。每学期开始前在后端环境变量中更新：

- `SCHEDULE_START_YEAR`、`SCHEDULE_START_MONTH`、`SCHEDULE_START_DATE`：第一教学周的第一天，默认 2024-09-01。
- `SCHEDULE_YEAR`、`SCHEDULE_TERM`：教务系统使用的学年和学期。

周次按 `Asia/Shanghai` 的日期计算，范围是第 1 到 20 周。开学日期过期时，课表会停在第 20 周。

## Deployment shape

- `development`：保持现状，直接使用仓库内 `docker-compose.yml`，前后端和 MySQL / Redis / MongoDB 一起起。
- `staging` / `production`：推荐拆开部署，前端单独构建，后端单独运行，数据库改为外部服务。
- 生产前端容器通过 HTTP 提供服务。`frontend/nginx.conf` 设置 CSP、`X-Content-Type-Options`、`Referrer-Policy`、`X-Frame-Options`、`Permissions-Policy`，但不设置 HSTS；请在终止 TLS 的上游代理或网关为 HTTPS 响应配置 `Strict-Transport-Security`。
- 缓存策略：`/assets/` 下的带哈希文件为 `public, max-age=31536000, immutable`，`/index.html` 和 `/theme.js` 为 `no-cache`，其余路径不设置 `Cache-Control`。
- 当前后端已支持以下外部连接配置：
  - MySQL：`DB_USERNAME`、`DB_JDBC_PARAMS`、`DB_JDBC_URL_APP`、`DB_JDBC_URL_LOG`、`DB_JDBC_URL_DATA`
  - Redis：`REDIS_USERNAME`、`REDIS_SSL_ENABLED`
  - MongoDB：`MONGO_URI`
- 若继续使用仓库内 staging / production compose，它们仍会按全栈模式启动本地 MySQL / Redis / MongoDB。

## Deployment notes

- Azure App Service 适合作为演示环境后端入口，保留 `*.azurewebsites.net` 域名；前端可部署在 Cloudflare Pages 或其他静态托管平台；数据库建议改为外部实例。
- 网页端由 `cloudflare-pages.yml` 构建两个站点：演示站（`CLOUDFLARE_PAGES_PROJECT` / `CLOUDFLARE_PAGES_URL`，只用本地演示数据）和真实登录站（`CLOUDFLARE_PAGES_LIVE_PROJECT` / `CLOUDFLARE_PAGES_LIVE_URL`，带学校选择）。真实登录站的变量未设置时跳过；启用后需把它的地址加入后端 `CORS_ALLOWED_ORIGIN_PATTERNS`。
- 本地根目录 `.env` 继续服务 `development`，建议保持 `SPRING_PROFILES_ACTIVE=development` 且默认指向 `localhost`。
- 演示 / 生产建议改用各自独立的环境变量配置，不要和本地开发共用同一份真实凭据，也不要直接把本地 `.env` 上传到部署平台。
- 当前 MySQL 仍按三套 schema（`DB_NAME` / `DB_NAME_LOG` / `DB_NAME_DATA`）组织；外部数据库也需要准备对应 schema，或者自行调整初始化策略。

### Free-tier probes and cold starts

- `/actuator/health/liveness` 只检查应用自身的存活状态，不访问 MySQL、MongoDB 或 Redis。仅判断进程是否存活的外部监控使用此端点，建议每 15 分钟最多请求一次，不用高频请求模拟 Always On。
- `/actuator/health` 保留完整的依赖健康检查。需要判断业务依赖是否可用时继续使用它；存活检查成功不能替代数据库连通性验收。`/actuator/health/readiness` 默认也不包含外部依赖，不能用它代替完整检查。
- Azure Health Check 的请求间隔由平台决定。若用于流量路由，继续检查关键依赖，不因减少探测开销而改成只检查存活。
- F1 不支持 Always On，允许空闲卸载。若启动或退出反复发生，先检查容器日志和计划级 `WPStopRequests` 配额，不要靠持续 ping 或重启处理 `QuotaExceeded`。
- JVM 容器可通过环境变量 `JAVA_TOOL_OPTIONS=-XX:TieredStopAtLevel=1` 减少启动阶段的 JIT 编译开销。先在低流量环境验证；该选项可能降低长时间运行时的吞吐量。现有 `java -jar` 入口由 JVM 自动读取 `JAVA_TOOL_OPTIONS`，不读取 `JAVA_OPTS`。已有选项须保留，回滚时恢复原值；原本未设置则移除该变量。
- 不直接缩小堆或全局启用 lazy initialization：先测量启动峰值和业务请求，避免 OOM 或把配置错误推迟到首次访问。修改 App Settings 会触发重启；调整参数时保持计划、SKU 与网络配置不变，部署前后核对出站 IP。

### 托管数据库与传输安全说明

- 本地集成测试与 CI 使用隔离 Docker 服务（MySQL 8.4、MongoDB 8.2、Redis 8.2），测试连接通过 `GDEI_UPGRADE_TEST_JDBC_BASE`、`GDEI_MONGO_TEST_PORT`、`GDEI_REDIS_TEST_PORT` 显式注入，测试夹具数据与演示数据隔离。
- 外部 MySQL、MongoDB 和 Redis 均需启用 TLS 并校验服务器证书。演示环境也适用这一要求。现有演示 Redis 若仍使用明文连接，视为未满足传输安全要求。先确认目标实例支持 TLS，再切换连接并验证。
