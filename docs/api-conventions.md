# API 约定

本文是跨端接口的维护约定。逐接口定义以 [`openapi.yaml`](openapi.yaml) 为唯一事实源；该文件由 Controller 请求/响应类型生成，CI 通过 `checkOpenApi` 校验它是否落后于代码。

## 单一事实源

- 不要手工编辑 `docs/openapi.yaml`。
- 修改 Controller 或 DTO 后运行 `./gradlew generateOpenApi`，提交生成结果。
- 提交前运行 `./gradlew checkOpenApi`。
- 请求和响应使用有类型的 DTO，不要用 `Map<String, Object>`；否则 OpenAPI 只能生成 `additionalProperties`，四端无法据此生成模型或校验字段。

## 鉴权

- 默认所有 `/api/**` 需要 `Authorization: Bearer <jwt>`。
- 服务端只读取 `Authorization: Bearer <jwt>`，没有其他令牌请求头，也没有刷新令牌；会话失效后重新登录。
- 放行路径以 `SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST` 为准，目前是 `/api/auth/login`、`/api/auth/logout`、`/api/module`、`/api/social/realtime`。`GET /api/schools` 和 `GET`、`POST /api/school-submissions` 按方法和完整路径放行。
- `/cron/*` 使用 `X-Cron-Secret`，属于内部任务接口，不进入 OpenAPI。
- Web 客户端附带 `X-Client-Type: WEB` 和 `Accept-Language`；服务端回写 `X-Request-ID` 用于追踪。
- 响应含机器译文时，服务端附带 `X-Machine-Translated: true`，客户端据此标明“机器翻译”。简体中文返回原文，繁体只做字形转换，都不带这个响应头。查看原文时用 `Accept-Language: zh-CN` 重新请求。
- 充值等幂等写接口使用 `Idempotency-Key`（兼容 `X-Idempotency-Key`）。

## 返回信封

- 纯状态：`JsonResult`，字段为 `code`、`success`、`message`，需要时带 `errorCode`。
- 带数据：`DataJsonResult<T>`，在上述字段之外增加 `data`。
- 成功：以 `success=true` 为准。部分历史接口构造 `JsonResult(true)` 时 `code` 为空，不要要求 `code=200`。
- 失败：`success=false`，`message` 是可展示文本，`errorCode` 是稳定的机器码。
- 头像、图片等二进制响应直接返回字节流，不使用信封。

## 错误语义

接口目前存在两套错误语义，客户端必须同时检查 HTTP 状态和 `success`：

- 新接口（包括 `/api/social/**`）：HTTP 状态码与业务错误一致，常见为 400、401、403、404、409、429、5xx，并返回 `errorCode`。
- 历史业务接口：可能返回 HTTP 200 + `success=false`，由 `GlobalRestExceptionHandler` 统一处理。
- 不要仅凭 HTTP 200 判断成功。
- 稳定错误码示例：`AUTH_REQUIRED`、`PRIVACY_RESTRICTED`、`CLIENT_MESSAGE_CONFLICT`。新增错误码写入 `ErrorConstantUtils` 或对应模块异常，并在 PR 中说明客户端处理方式。

## 登录与学校

- `GET /api/schools` 无需登录，返回 `data` 数组，元素为 `id`、`name`、`capabilities`、`isDefault`、`experimental`。实验性标记仅供展示，缺省为 `false`。客户端只有一所学校时不需要选择。校名 `name` 按 `Accept-Language` 显示，未指定时返回原名。
- `GET /api/school-submissions` 无需登录，`data` 为布尔值，关闭时客户端隐藏建议入口。
- `POST /api/school-submissions` 无需登录，提交 `{"url":"https://jw.example.edu.cn/jwglxt"}`，最长 512 个字符。成功时 `data=ACCEPTED` 表示已收到（含已在等待验证），`data=ALREADY_AVAILABLE` 表示已启用或已配置。
- 网址不符合条件统一返回 HTTP 400 和 `SCHOOL_URL_UNSUPPORTED`。关闭时返回 HTTP 200 和 `FEATURE_NOT_ENABLED`。每个 IP 每 24 小时最多提交 3 次，全站每 24 小时最多新增 20 所，超限或目录已满返回 HTTP 429 和 `Retry-After`。
- `POST /api/auth/login` 可选带 `schoolId`；省略等同默认学校 `gdei`。演示账号用户名在默认学校下自动走演示登录。
- 非 GDEI 学校的用户名在服务端内部为 `<schoolId>:<rawUsername>`（GDEI 与演示保持原始用户名）；客户端始终提交原始用户名。
- 目录中的 `capabilities` 目前取值为 `academic`、`card`；适配器学校只会出现 `academic` 或为空。空数组表示只能登录。
- 未启用或未知的 `schoolId` 返回 HTTP 400 和 `errorCode=SCHOOL_NOT_AVAILABLE`，客户端应刷新学校列表。
- 功能未启用时返回 HTTP 200、`success=false` 和 `errorCode=FEATURE_NOT_ENABLED`。
- 非 GDEI 学校通过正方查询成绩时，当前学年不可查返回 HTTP 200、`success=false` 和 `errorCode=ACADEMIC_YEAR_UNAVAILABLE`。
- 同一账号密码错误次数达到阈值返回 HTTP 429、`Retry-After`（秒）和 `errorCode=LOGIN_THROTTLED`。登录接口的请求限流同样返回 429 和 `Retry-After`，但没有 `errorCode`。
- 多学校支持是可选附加能力，默认关闭，且未在真实校园系统上验证；配置见 [`environment-matrix.md`](environment-matrix.md#多学校与正方适配器)。

## 分页

- `start` 是从 0 开始的偏移量，`size` 是每页数量。
- 现有路径形式 `/start/{start}/size/{size}` 保留；部分列表接口固定页大小（例如 marketplace 10、delivery 25），以 OpenAPI 描述为准。
- 新接口使用查询参数 `start`、`size`，不要新增路径形式的分页参数；同一接口只使用一种风格。
- 支持继续翻页的列表返回 `nextStart`（或游标）和 `hasMore`，不要让客户端猜测是否还有下一页。

## 命名

- 路径段使用小写 kebab-case，例如 `/api/campus-credential`、`/api/graduate-exam`。
- 资源使用复数名词；单个资源使用 `/{id}`。旧的 `/资源/id/{id}` 已移除，不再映射；保留它会在路由层与真实 id 冲突。
- 读操作使用 GET，创建使用 POST，全量替换使用 PUT，局部更新使用 PATCH，删除使用 DELETE。
- 非 CRUD 动作可以使用子资源或动作段，例如 `/conversations/{id}/read`、`/card/lost`，但同一模块内保持一致。
- JSON 字段使用 lowerCamelCase。
- 路径变量使用 `{id}` 或 lowerCamelCase，例如 `{orderId}`；同一资源保持一致。

## 版本与兼容

- 当前不使用 `/v1` 路径版本；OpenAPI 的 `info.version` 表示契约修订日期，不是应用版本。
- 只做向后兼容的增量修改。删除或重命名路径、字段属于破坏性变更。
- 服务端、Android、iOS、微信小程序和 Web 共享同一契约。破坏性变更必须四端确认，并保留至少一个发布周期的旧路径或字段。
- 旧路径迁移按模块进行，不要一次性全量重命名。

## 课表周次

`GET /api/schedule` 的可选查询参数 `week` 和响应 `data.week`：

| 请求 | 响应 `week` 与课程 |
| --- | --- |
| 省略，GDEI | 后端计算的当前教学周，只含该周课程 |
| 省略，非 GDEI 学校 | `0`，全部课程 |
| `week=0` | `0`，全部课程 |
| `week=N` | `N`，只含该周课程 |

- `week: 0` 表示没有可用的校历，客户端应显示"全部周"状态，不要用它推算日期或当前周。Web 端见 `frontend/src/views/schedule/scheduleWeeks.js`。
- 全部课程已合并用户自建课程；教务课程是否已有周次范围以每门课的 `minScheduleWeek` / `maxScheduleWeek` 为准。

## 作息时间

`GET /api/schedule/section-times` 返回各校区每节课的起止时间，鉴权和返回信封与 `/api/schedule` 相同，用于客户端计算“下一节课”。

```json
{
  "success": true,
  "data": {
    "version": "2026.12.09",
    "effectiveFrom": "2026-09-01",
    "reference": false,
    "timeZone": "Asia/Shanghai",
    "defaultCampus": "haizhu",
    "campuses": [
      { "id": "haizhu", "name": "海珠校区", "periods": [{ "number": 1, "start": "08:30", "end": "09:10" }] }
    ]
  }
}
```

- 数据来自 `src/main/resources/section-times.xml`，启动时校验（时间格式、起止先后、节次递增且不重叠、默认校区存在），无效则启动失败。
- `reference: false` 表示已按广东第二师范学院教务部官方上课时间表（`https://www.gdei.edu.cn/jwc/145/list.htm`）核对配置；如遇后续调整只需改该文件。
- 未列出的节次没有已知时间，客户端按未知处理。`name` 为简体中文，客户端按 `id` 本地化。
- 校区不按用户存储，由客户端选择，缺省用 `defaultCampus`。

## 国际化

- 客户端通过 `Accept-Language` 传递语言：`zh-CN`、`zh-HK`、`zh-TW`、`en`、`ja`、`ko`。
- 服务端错误 `message` 会本地化；`errorCode` 不本地化，客户端应基于它分支。
- 动态内容翻译由服务端白名单（`I18nFieldConfig`）控制，默认关闭；法律文本始终显示中文原版。
- 首次请求返回原文并在后台翻译，之后的请求返回译文；翻译失败时保留原文。客户端不得根据可翻译字段的文字做判断，也不得把它们回填到编辑表单；作者请求自己的二手或失物详情时始终得到原文。

## WebSocket

- `/api/social/realtime` 是 WebSocket 握手路径，不在 OpenAPI 中。
- 握手后首帧发送认证信息，5 秒内未认证会被关闭；详细行为见 [`social-messaging.md`](social-messaging.md)。
