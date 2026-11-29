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
    API --> Chsi[学信网]
    API --> SMS[短信 / 邮件服务]
    API --> OSS[对象存储 S3 / R2]
    API --> MySQL[(MySQL)]
    API --> Mongo[(MongoDB)]
    API --> Redis[(Redis)]
```

服务端不存储学校系统的原始页面，只保存模拟登录会话、业务数据和必要的缓存。学校系统不可用时，读取链路降级为缓存或明确错误，不把上游故障伪装成成功。

## 2. 容器与运行单元

| 单元 | 职责 | 入口 |
| --- | --- | --- |
| 后端 | REST API、WebSocket、定时任务、模拟登录与数据聚合 | `src/main/java` |
| 网页端 | 面向学生的 Web 界面 | `frontend/` |
| Android | Jetpack Compose + MVVM + Repository | 独立仓库 |
| iOS | SwiftUI + MVVM + Repository | 独立仓库 |
| 小程序 | 微信小程序 + WeUI | 独立仓库 |
| MySQL | 业务主库、日志库、数据查询库 | 三个 schema |
| MongoDB | 课表、成绩、新闻、馆藏等文档型缓存 | `spring.data.mongodb` |
| Redis | JWT 会话撤销、验证码、限流、热点缓存 | `spring.data.redis` |
| 对象存储 | 头像、图片、附件 | S3 兼容接口 |

## 3. 代码结构

```text
src/main/java/cn/gdeiassistant/
├── core/          业务模块，按领域分包（controller / service / mapper / pojo）
├── common/        共享内核：配置、过滤器、异常、SPI、工具、实体
├── integration/   校外系统客户端：CAS、教务、图书馆、校园卡、学信网、新闻
├── scheduler/     进程内定时任务
└── GdeiAssistantApplication.java
frontend/          Vue 3 + Vite + Vitest + Playwright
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

1. 客户端提交校园账号凭据，服务端通过 CAS / 教务系统完成模拟登录。
2. 校园会话凭据加密后落库，敏感字段由 `ENCRYPT_PRIVATE_KEY` 保护。
3. 服务端签发 JWT，客户端后续请求携带 `Authorization: Bearer <jwt>`；`JwtSessionIdFilter` 只读取这个标准头。
4. `JwtSessionIdFilter` 校验签名和 Redis 中的会话撤销状态；注销会使对应会话立即失效。
5. `/cron/*` 使用 `X-Cron-Secret`，不进入用户 JWT 体系。

### 6.2 校园数据查询

读取优先走缓存；缓存未命中时通过 `integration/*Client` 访问上游，写入 MongoDB 或 MySQL 查询库。新的社交类接口使用稳定 `errorCode`；历史教务/查询接口的超时和识别失败仍可能返回 HTTP 200、`success=false` 和数字 `code`，并不带 `errorCode`。客户端必须同时检查 HTTP 状态、`success` 和 `errorCode` 是否存在，不能假设所有上游失败都有稳定错误码。

### 6.3 社交实时通道

`/api/social/realtime` 是原生 WebSocket JSON 通道，不使用 STOMP/SockJS。握手后首帧发送认证信息，5 秒内未认证会被关闭；认证、重连和登出清理由 `SocialRealtimeManager` 负责。详细行为见 [`social-messaging.md`](social-messaging.md)。

### 6.4 文件上传

上传走 `core/objectstorage`，服务端生成对象 key 并记录元数据；客户端不直接持有对象存储密钥。图片类型、大小和访问范围在服务端校验。

### 6.5 账号注销

`core/deletion` 负责注销申请、清理任务和跨存储处置。清理任务按阶段执行并可重试，但不同数据的处置不同：账号、会话、关注/拉黑关系和 WebSocket 连接被删除；照片和评论保留内容但作者匿名化；既有私信会话按 [`social-messaging.md`](social-messaging.md) 保留只读历史。注销不是对所有内容的物理删除，界面和文档不能用“彻底删除全部数据”表述。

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
| `common` 体积 | 约 247 个文件，`pojo` 90、`exception` 57 | 新增共享类型前先确认是否应留在领域模块 |
| JSON 库 | Jackson 2 兼容层、Jackson 3、fastjson2、Gson 并存 | 新代码只用 Jackson 3；遗留白名单只减不增 |
| 跨模块 Mapper | 25 条遗留导入、2 个双向环 | 清理后同步缩减守卫测试白名单 |
| 契约分发 | OpenAPI 由服务端生成，客户端手写模型 | 后续评估发布 spec 产物并生成客户端类型 |
| 架构文档 | 本文之前只有零散模块说明 | 结构性变更同步更新本文 |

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
