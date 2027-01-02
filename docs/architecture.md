# 系统架构

本文描述服务端、网页端和三个原生客户端的整体结构、数据归属和关键链路。逐接口契约以 [`openapi.yaml`](openapi.yaml) 为准，环境与部署细节见 [`environment-matrix.md`](environment-matrix.md)，模块内约束见 [`../src/main/java/cn/gdeiassistant/core/AGENTS.md`](../src/main/java/cn/gdeiassistant/core/AGENTS.md)。

## 1. 系统上下文

```mermaid
flowchart LR
    Web[Vue 3 网页端] --> API[Spring Boot API]
    Android[Android 客户端] --> API
    iOS[iOS 客户端] --> API
    Mini[微信小程序] --> API
    API --> CAS[学校 CAS]
    API --> Edu[教务系统]
    API --> Library[图书馆系统]
    API --> Card[校园卡系统]
    Admin[管理后台] --> API
    API -.可选.-> Adapter[正方 / 强智 / 树维适配服务]
    Adapter -.-> ZF[其他学校的教务系统]
    API --> Chsi[学信网]
    API --> SMS[短信 / 邮件服务]
    API --> OSS[对象存储 S3 / R2]
    API --> MySQL[(MySQL)]
    API --> Mongo[(MongoDB)]
    API --> Redis[(Redis)]
```

其他学校的接入是可选附加能力，默认关闭，见 [6.1](#61-登录与鉴权)、[正方适配器](../adapters/zfsoft/README.md)、[强智适配器](../adapters/qiangzhi/README.md)和[树维适配器](../adapters/supwisdom/README.md)。

服务端不存储学校系统的原始页面，只保存模拟登录会话、业务数据和必要的缓存。学校系统不可用时，读取链路降级为缓存或明确错误，不把上游故障伪装成成功。

## 2. 容器与运行单元

| 单元 | 职责 | 入口 |
| --- | --- | --- |
| 后端 | REST API、WebSocket、定时任务、模拟登录与数据聚合 | `src/main/java` |
| 网页端 | 面向学生的 Web 界面 | `frontend/` |
| 管理后台 | 运营概览、举报、反馈、公告、用户治理和审计日志，Docker Compose 的可选 profile | `admin/` |
| 正方、强智、树维适配服务 | 可选的内部 HTTP 服务，只在配置了适配器地址时被调用 | `adapters/zfsoft/`、`adapters/qiangzhi/`、`adapters/supwisdom/` |
| Android | Jetpack Compose + MVVM + Repository | 独立仓库 |
| iOS | SwiftUI + MVVM + Repository | 独立仓库 |
| 小程序 | 微信小程序原生框架 | 独立仓库 |
| MySQL | 业务主库、日志库、数据查询库 | 三个 schema |
| MongoDB | 课表、成绩、新闻、馆藏等文档型缓存 | `spring.data.mongodb` |
| Redis | JWT 会话撤销、验证码、限流、正方会话缓存、热点缓存 | `spring.data.redis` |
| 对象存储 | 头像、图片、附件 | S3 兼容接口 |

## 3. 代码结构

```text
src/main/java/cn/gdeiassistant/
├── core/          业务模块，按领域分包（controller / service / mapper / pojo）
├── common/        共享内核：配置、过滤器、异常、SPI（含 spi/campus）、限流、工具、实体
├── integration/   校外系统客户端：CAS、教务、图书馆、校园卡、学信网、新闻、正方适配器
├── scheduler/     进程内定时任务
└── GdeiAssistantApplication.java
adapters/          可选的正方、强智、树维适配服务（Python），独立部署
frontend/          Vue 3 + Vite + Vitest + Playwright
admin/             管理后台，Vue 3 + Vite
deploy/            适配服务的独立主机部署
design/            设计令牌源文件与三端生成产物
db-init/           MySQL / MongoDB / Redis 初始化脚本
```

`core` 当前有约 60 个领域包，较大的包括 `capability`、`userprofile`、`social`、`charge`、`secret`、`profile`、`photograph`、`lostandfound`、`express`、`delivery`、`dating`、`topic`。新增业务优先新建 `core/<domain>`，不要把逻辑堆进 `common`。

## 4. 分层与依赖方向

依赖只允许从外向内：

```text
controller → service → mapper / integration
                 ↕
             common/spi
```

硬约束由 `LayerDependencyGuardTest` 和 `RegistrationGuardTest` 在 CI 中执行：

- `common` 和 `integration` 不得反向依赖 `core.*`；跨层能力先在 `common/spi` 定义窄接口。
- `core/<module>` 之间不得新增对其他模块 `mapper` 的直接注入，跨领域调用走目标模块的 `Service`。
- 不得新增 `core` 模块之间的双向包依赖环。
- 每个 `core/**/mapper` 包必须且只能注册到一个数据源。

遗留白名单在 `LayerDependencyGuardTest` 中显式列出，清理后应同步缩减；不要往白名单里加新条目。

### 4.1 校园网关

学校相关的上游访问通过 `common/spi/campus` 的窄接口隔离，`core` 业务服务只依赖接口：

| 接口 | 职责 | 实现 |
| --- | --- | --- |
| `AcademicProvider` | 成绩（按年份下标，`-1` 为最新）和学生课表，`usesCache()` 说明是否使用 MongoDB 缓存 | `core/campus/GdeiAcademicProvider`、`core/campus/AdapterAcademicProvider`、`core/demo/DemoAcademicProvider` |
| `CardProvider` | 校园卡信息与消费流水（只读） | `core/campus/GdeiCardProvider`、`core/demo/DemoCardProvider` |
| `AuthProvider` | 按学校的登录校验，返回规范化的原始用户名 | `core/userlogin/service` 下的 `GdeiCasAuthProvider`、`AdapterAuthProvider`、`DemoAuthProvider` |

- `AcademicProviderRegistry` 和 `CardProviderRegistry` 按学校 id 查找实现；同一学校重复注册会使启动失败。`SchoolResolver`（`core/campus/DefaultSchoolResolver`）由用户名前缀或演示账号判定学校。
- `GradeService`、`ScheduleService`、`CardQueryService` 及对应的 Cron 服务经注册表取实现；GDEI 的抓取与解析代码在 `core/campus/Gdei*Provider`，通过 `integration/*Client` 访问上游。
- `AdapterAcademicProvider` 只在配置了 `campus.adapters.<kind>.base-url` 且学校声明 `academic` 能力时注册；它经 `integration/campusadapter` 调用适配服务，不缓存教务响应。
- 学校主体（principal）规则：GDEI 与演示账号沿用不带前缀的原始用户名，其他学校为 `<schoolId>:<rawUsername>`（`SchoolPrincipal`）。
- `LegacyCampus` 把仍直接调用 GDEI 上游的业务默认拒绝给非遗留主体，抛出 `FeatureNotEnabledException`。成绩与课表经 `LegacyCampus.academicUser` 放行已启用 `academic` 的学校。
- 可复用的提供者契约测试在 `src/test/java/cn/gdeiassistant/common/spi/campus/`：`AcademicProviderContractTest`、`CardProviderContractTest` 是抽象基类，新实现继承它们并提供夹具；`SchoolPrincipalTest` 覆盖主体规则。

## 5. 数据归属

| 数据 | 主存储 | 说明 |
| --- | --- | --- |
| 用户、资料、隐私、社交关系、二手、跑腿、失物、话题 | MySQL `app` | 业务事实源 |
| 登录日志、操作日志、审计记录 | MySQL `log` | 只追加，不参与业务事务 |
| 公告、电费、黄页等查询结果 | MySQL `data` | 由 `DataDataSourceConfig` 扫描的查询数据 |
| 课表、成绩、新闻、馆藏等文档 | MongoDB | `GradeDaoImpl` / `ScheduleDaoImpl` 等直接使用 `MongoTemplate`；上游派生数据可重建，但 `customSchedule` 等用户自建课表是持久业务数据，不能用上游回填 |
| JWT 会话撤销、验证码、限流计数 | Redis | 允许丢失，丢失等价于重新登录或重新获取验证码 |
| 头像、图片、附件 | 对象存储 | 数据库只保存 key 与元数据 |

三套 MySQL schema 由 `AppDataSourceConfig`、`LogDataSourceConfig`、`DataDataSourceConfig` 分别扫描，事务管理器不跨库。跨库一致性通过业务补偿和幂等键处理，不使用分布式事务。

## 6. 关键链路

### 6.1 登录与鉴权

1. 客户端提交校园账号凭据，可选带 `schoolId`；省略时为 GDEI。服务端经 `UserLoginService` 找到该学校的 `AuthProvider`：GDEI 走 CAS / 教务模拟登录，演示账号走 `DemoAuthProvider`，其他学校经对应的适配服务。
2. 校园会话凭据加密后落库，敏感字段由 `ENCRYPT_PRIVATE_KEY` 保护；适配器学校要求字段加密已启用，否则启动失败。
3. 登录前先按账号做失败计数检查，见 [6.1.1](#611-学校目录与登录节流)。通过后服务端签发 JWT，载荷含 `sessionId`、应用内用户名和实际登录学校（仅供展示），客户端后续请求携带 `Authorization: Bearer <jwt>`；`JwtSessionIdFilter` 只读取这个标准头。
4. `JwtSessionIdFilter` 校验签名和 Redis 中的会话撤销状态；注销会使对应会话立即失效。
5. `/cron/*` 使用 `X-Cron-Secret`，不进入用户 JWT 体系。

#### 6.1.1 学校目录与登录节流

- `GET /api/schools` 无需登录，返回已启用学校的 `id`、`name`、`capabilities`、`isDefault`、`experimental`（`SchoolController`、`SchoolCatalog`）。默认学校必须是 `gdei` 且启用；未配置 `campus.schools` 时使用内置学校。可选的 `SchoolDirectory` 按需刷新业务库目录，按 ID 追加实验性学校，登录、教务路由和会话绑定共用同一快照。
- 目录首次加载失败时，依赖目录的登录和会话校验返回 HTTP 503。确认学校未启用或未知后，登录返回 HTTP 400 和 `errorCode=SCHOOL_NOT_AVAILABLE`。非遗留学校（GDEI 与演示以外）的其他数据接口默认拒绝；只有声明 `academic` 能力的适配学校开放成绩和课表。
- 同一账号连续输错密码达到阈值后返回 HTTP 429、`Retry-After` 和 `errorCode=LOGIN_THROTTLED`；计数键是规范化主体的哈希，登录成功后清空。登录接口另有 `@RateLimit` 请求限流。
- 两种限流由 `common/ratelimit/SlidingWindowRateLimiter` 实现，计数存 Redis；Redis 不可用时退回单进程内存窗口，多实例间不共享计数。
- 配置项、默认值和启动校验见 [`environment-matrix.md`](environment-matrix.md#多学校与正方适配器)。其他学校的支持是可选附加能力，默认关闭，且尚未在真实校园系统上验证。

### 6.2 校园数据查询

读取优先走缓存；缓存未命中时通过 `integration/*Client` 访问上游，写入 MongoDB 或 MySQL 查询库。成绩、课表和校园卡经 4.1 的提供者，其余查询（四六级、空教室、评教、图书与馆藏、研考、充值等）仍由各 `core` 服务直接调用 `integration` 客户端，并只对遗留主体开放。

课表 `GET /api/schedule` 未指定周次时，GDEI 返回当前教学周，非遗留学校返回全部课程（`week: 0`）；显式 `week=0` 对所有学校返回全部课程。

新的社交类接口使用稳定 `errorCode`；历史教务/查询接口的超时和识别失败仍可能返回 HTTP 200、`success=false` 和数字 `code`，并不带 `errorCode`。客户端必须同时检查 HTTP 状态、`success` 和 `errorCode` 是否存在，不能假设所有上游失败都有稳定错误码。

### 6.3 社交实时通道

`/api/social/realtime` 是原生 WebSocket JSON 通道，不使用 STOMP/SockJS。握手后首帧发送认证信息，5 秒内未认证会被关闭；重连、补拉和登出清理由各客户端负责。详细行为见 [`social-messaging.md`](social-messaging.md)。

### 6.4 文件上传

上传走 `core/objectstorage`，服务端生成对象 key 并记录元数据；客户端不直接持有对象存储密钥。图片类型、大小和访问范围在服务端校验。

### 6.5 账号注销

`core/deletion` 负责注销申请、清理任务和跨存储处置。清理任务按阶段执行并可重试，但不同数据的处置不同：账号、会话、关注/拉黑关系和 WebSocket 连接被删除；照片和评论保留内容但作者匿名化；二手、失物和快递代取记录只把账号名换成代号，联系方式、地址和 IP 记录不清除；既有私信会话按 [`social-messaging.md`](social-messaging.md) 保留只读历史。注销不是对所有内容的物理删除，界面和文档不能用“彻底删除全部数据”表述。

### 6.6 内容举报

1. 客户端提交 `POST /api/moderation/report`，带模块、目标编号、固定原因代码（`spam`、`abuse`、`sexual`、`fraud`、`privacy`、`other`）和可选说明。
2. `AdminReportService` 先确认目标对用户可见，已删除或不可见时拒绝；同一人对同一目标的举报在处理前只保留一条。
3. 举报用户时，客户端提交公开编号，由 `common/spi/ReportTargetResolver` 换成账号后入库；响应不返回举报记录，避免泄露对方账号。
4. 管理员在管理后台查看和处理。

## 7. 契约与多端一致

- `docs/openapi.yaml` 由 Controller 和 DTO 生成，`./gradlew checkOpenApi` 阻止契约落后于代码。
- 请求和响应使用有类型 DTO，禁止用 `Map<String, Object>` 代替模型。
- 破坏性变更必须四端确认，并保留至少一个发布周期的旧路径或字段；约定见 [`api-conventions.md`](api-conventions.md)。
- `design/tokens.json` 是颜色、字号、间距的唯一来源，生成 Kotlin、Swift、WXSS 产物；`check:design-tokens` 校验同步。
- 客户端各自维护契约测试；服务端字段变更应先更新 OpenAPI，再更新客户端模型和测试。

## 8. 部署形态

| 环境 | 入口 | 数据 |
| --- | --- | --- |
| development | `docker compose up -d` | 仓库内 MySQL / Mongo / Redis |
| staging | 独立后端 + 独立前端 | 外部数据库，启用 TLS |
| production | 独立后端 + 独立前端 | 外部数据库，启用 TLS |

生产必须显式提供 `DB_PASSWORD`、`JWT_SECRET`、`CRON_SECRET`、`ENCRYPT_ENABLE=true`、`ENCRYPT_PRIVATE_KEY`；外部 Redis 需 `REDIS_SSL_ENABLED=true`。完整矩阵和轮换建议见 [`environment-matrix.md`](environment-matrix.md)。

## 9. 已知技术债

| 项 | 现状 | 约束 |
| --- | --- | --- |
| `common` 体积 | 文件较多，集中在 `pojo` 和 `exception` | 新增共享类型前先确认是否应留在领域模块 |
| JSON 库 | Jackson 2 兼容层、Jackson 3、fastjson2 并存，Gson 只用于测试 | 新代码只用 Jackson 3；遗留白名单只减不增 |
| 校园网关覆盖面 | 只有成绩、课表、校园卡读取走 `AcademicProvider` / `CardProvider`；校园卡挂失、四六级、空教室、评教、图书与馆藏、研考、充值等仍直接调用 `integration` 客户端 | 新增学校能力先补提供者接口，再迁移调用点；未迁移的功能对非遗留学校保持拒绝 |
| 适配器学校验证 | 正方、强智、树维适配器和网关只有离线测试，没有任何真实校园系统的验证 | 启用前自行验证，见各适配器的 README |
| 跨模块 Mapper | 遗留的跨模块导入和双向环列在 `LayerDependencyGuardTest` | 清理后同步缩减守卫测试白名单 |
| 契约分发 | OpenAPI 由服务端生成，客户端手写模型 | 后续评估发布 spec 产物并生成客户端类型 |

## 10. 变更检查

```bash
./gradlew check architectureCoverage jacocoTestReport
./gradlew checkOpenApi
npm run build --prefix frontend
npm run test:unit --prefix frontend
npm run check:design-tokens --prefix frontend
```

改 `core/` 或架构边界时，至少运行：

```bash
./gradlew test --tests "cn.gdeiassistant.architecture.*"
```
