# GdeiAssistant | 广东第二师范学院校园助手系统

![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-brightgreen.svg)
![JDK](https://img.shields.io/badge/JDK-17-blue.svg)
![Vue](https://img.shields.io/badge/Vue-3.5-4FC08D.svg)
![Vite](https://img.shields.io/badge/Vite-8-646CFF.svg)
![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-4-06B6D4.svg)
![License](https://img.shields.io/badge/License-Apache%202.0-orange.svg)

广东第二师范学院校园助手系统的服务端与网页端，配套 Android、iOS 和微信小程序客户端。

学生用它查课表、成绩、借阅、跑腿和二手市场。后端通过模拟登录对接学校教务系统，把分散在多个校内系统里的信息统一成一套 API。

> **本项目是校园助手类项目，不代表学校官方服务。** 使用前请阅读 [法律、隐私与安全提示](#法律隐私与安全提示)。

**目录**

- [功能](#功能)
- [快速开始](#快速开始)
- [配置](#配置)
- [技术栈](#技术栈)
- [设计系统](#设计系统)
- [AI 服务](#ai-服务)
- [项目结构](#项目结构)
- [测试](#测试)
- [多端契约](#多端契约)
- [界面预览](#界面预览)
- [客户端与官网](#客户端与官网)
- [法律、隐私与安全提示](#法律隐私与安全提示)
- [贡献](#贡献)
- [许可证](#许可证)

## 功能

| 模块 | 内容 |
| --- | --- |
| 教务 | 课表、成绩、四六级、考研、空教室、教学评价、体测 |
| 图书 | 借阅查询、续借、馆藏检索 |
| 生活 | 校园卡、电费、黄页、跑腿、二手市场、失物招领 |
| 社交 | 话题、树洞、表白墙等社区，评论、关注、私信，举报内容和用户 |
| 账号 | 校园账号绑定、JWT 会话、注销与数据清理 |

后端通过爬虫模拟登录获取校内数据，所以它是一套**有状态**的系统：JWT 标识客户端会话，Redis 负责校验会话撤销并保存上游登录状态。

## 快速开始

需要 Docker 与 Docker Compose。前端本地开发另需 Node.js `24.14.1 LTS`（仓库提供 `.nvmrc`）。

```bash
cp .env.template .env
# 编辑 .env，至少填 DB_PASSWORD 和 JWT_SECRET，模板里有注释
docker compose up -d
```

起来之后：

- 后端 API：`http://localhost:8080/api`
- 前端：`http://localhost:5173`
- 管理后台（可选 profile）：`docker compose --profile admin up -d` 启动后访问 `http://localhost:5174`；首次引导超级管理员可在 `.env` 中设置 `GDEIASSISTANT_ADMIN_BOOTSTRAP_USERNAMES`（逗号分隔的校园账号用户名，仅首次初始化写入 `user_role` 表）。

看日志 `docker compose logs -f backend`，停止 `docker compose down`。

Spring Boot 4 内嵌 Web 容器，不需要单独装 Tomcat 或部署 WAR。

### 只跑后端

```bash
./gradlew bootRun
```

会自动加载根目录 `.env`，按 `development` 语义启动。

### 只跑前端

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器默认运行在 `http://localhost:5173`，如需直连本地后端，可在 `frontend/vite.config.js` 或环境变量中配置接口代理；无本地教务服务时，也可在登录页或数据源开关中切换为本地 Mock 演示模式。详见 [frontend/README.md](frontend/README.md)。

## 配置

根目录 `.env` **只服务本地 `development`**，供 `./gradlew bootRun`、`docker compose up -d` 和本地前后端联调用。

三种环境语义：

| 环境 | 用途 | 部署形态 |
| --- | --- | --- |
| `development` | 本地开发 | 仓库内全栈 Docker |
| `staging` | 演示 / 测试 | 前后端与数据库拆开部署 |
| `production` | 正式环境 | 前后端与数据库拆开部署 |

`staging` 和 `production` **不要**复用本地 `.env`，改用各自独立的环境变量配置，例如 Azure App Service App Settings、CI Secret、部署平台 Secret 文件。

登录接口先按会话或 IP 限流，再检查账号。默认情况下，同一账号在 15 分钟内输错密码 5 次就会触发账号限流，登录成功会清空失败记录。两种限流都返回 HTTP 429 和 `Retry-After`（等待秒数），账号限流还会返回 `errorCode=LOGIN_THROTTLED`。可通过 Spring 属性 `app.login-throttle.max-failures`（默认 `5`）和 `app.login-throttle.window-seconds`（默认 `900`）调整账号限流。计数存 Redis，Redis 不可用时退回单进程内存窗口。

### GitHub 发布前端

Cloudflare Pages 发布统一从 GitHub Actions 的 `Cloudflare Pages Deploy`
工作流执行，不依赖维护者本机。仓库需要 `web-production` Environment，并在其中配置：

- Secrets：`CLOUDFLARE_ACCOUNT_ID`、`CLOUDFLARE_API_TOKEN`；Token 只授权目标
  Cloudflare 账户的 Pages Edit。
- Variables：`CLOUDFLARE_PAGES_PROJECT`、`CLOUDFLARE_PAGES_URL`、
  `VITE_APP_BASE_API`。

手动运行默认只构建并核对 Cloudflare 项目访问；将 `dry_run` 设为 `false`
才发布。`master` 上的 Frontend CI 成功后仍会自动发布，发布完成后会回读生产部署并验证首页。

### 生产 / 预发必填

缺任何一项都会 fail-fast 拒绝启动：

| 变量 | 说明 |
| --- | --- |
| `DB_PASSWORD` | 数据库密码 |
| `JWT_SECRET` | JWT 签名密钥，至少 32 位随机串 |
| `CRON_SECRET` | 定时任务触发密钥 |
| `ENCRYPT_ENABLE=true` | 必须启用敏感字段加密（校园凭证等） |
| `ENCRYPT_PRIVATE_KEY` | AES 加密密钥 |
| `REDIS_SSL_ENABLED=true` | 连接外部 Redis 时启用 TLS |

外部数据库常用变量：MySQL 的 `DB_USERNAME`、`DB_JDBC_PARAMS`、`DB_JDBC_URL_APP`、`DB_JDBC_URL_LOG`、`DB_JDBC_URL_DATA`；Redis 的 `REDIS_USERNAME`、`REDIS_SSL_ENABLED`；MongoDB 的 `MONGO_URI`。MySQL 目前仍用三套 schema：`DB_NAME`、`DB_NAME_LOG`、`DB_NAME_DATA`。

`JWT_SECRET`、`CRON_SECRET`、`ENCRYPT_PRIVATE_KEY` 需要定期轮换。轮换前先评估已签发 Token 和已加密数据的兼容策略。完整矩阵见 [`docs/environment-matrix.md`](docs/environment-matrix.md)。

从 [ip2region 开源数据](https://github.com/lionsoul2014/ip2region/tree/master/data) 下载 `ip2region_v4.xdb` 和 `ip2region_v6.xdb`，通过只读挂载提供给服务端。默认目录为 `/data`，可用 `IP2REGION_IPV4_PATH` 和 `IP2REGION_IPV6_PATH` 覆盖。应用在本机查询 IP 属地。开源数据不定期更新，替换文件后重启服务。

### 可选的多学校登录与教务查询

除 GDEI 外，其他学校的接入是可选附加能力，默认关闭：`GET /api/schools` 只列出 GDEI（启用演示账号时还有演示学校），登录不带 `schoolId` 即为 GDEI。

[正方](adapters/zfsoft/README.md#java-gateway)、[强智](adapters/qiangzhi/README.md)和[树维](adapters/supwisdom/README.md)适配器尚未通过任何真实校园系统验证，只有离线测试。启用前需配置内部适配器、学校白名单和 AES 字段加密。适配器学校默认仅支持登录；在 `capabilities` 中声明 `academic` 后可查询成绩和学生课表，未指定周次时返回全部课程（`week: 0`）。非 GDEI 学校的其他功能默认拒绝。

配置项、默认值和启动校验见 [`docs/environment-matrix.md`](docs/environment-matrix.md#多学校与正方适配器)，接口约定见 [`docs/api-conventions.md`](docs/api-conventions.md#登录与学校)。

## 技术栈

| 端 | 技术 |
| --- | --- |
| 后端 | JDK 17、Spring Boot 4.1、MySQL 8、MyBatis-Plus、MongoDB、Redis、Gradle（使用仓库自带 wrapper）、GraalVM Native Image（可选） |
| 前端 | Vue 3.5、Vue Router 5、Vue I18n 11、Vite 8、Tailwind CSS 4、Reka UI 2、Axios、Vitest 5、Playwright、Node.js 24.14.1 LTS |

项目适配了 Docker 容器化和 GraalVM Native Image，可以编译成原生二进制运行。

## 设计系统

四端共用一套岭南风景与配色：首页和登录页是陈家祠、骑楼、五羊石像与广州塔组成的街景，其他页面各有一座地标。提供浅色、深色和跟随系统三种外观，以及 4 档字号和 6 种语言，不提供可选主题色。

- 颜色、字号与间距由 [`design/tokens.json`](design/tokens.json) 生成到四端，图画的上色与生成方式见 [design/README.md](design/README.md)。
- 网页端的页面规则见 [docs/design.md](docs/design.md)，其他端见各自仓库的 `docs/design.md`。

## AI 服务

成绩、课表这些数据靠模拟登录拿到，但文本处理、图片识别这类任务走独立的 AI 服务层：境内外路由、直连与聚合平台、官方 `latest` 别名与定时模型更新都在那一层。

接入方式和配置见 [AI 服务说明](docs/ai-services.md)。

## 项目结构

```text
GdeiAssistant/
├── src/main/java/             # 后端 Java 源码
├── frontend/                  # 前端 Vue 3.5 + Vite 8 源码
├── admin/                     # 管理后台（Vue 3 + Vite）
├── adapters/                  # 可选的正方、强智、树维适配服务（默认不启用）
├── deploy/adapter-host/       # 适配服务的独立主机部署
├── design/                    # 多端共享 Design Tokens 与生成器
├── assets/screenshots/        # README 界面预览截图
├── db-init/                   # 数据库初始化
│   ├── mysql/                 # 结构与 Mock 数据
│   └── mongodb/
├── docs/                      # 架构、接口契约与运维说明
├── docker-compose.yml         # 本地全栈编排
└── .env.template              # 环境变量模板
```

另有 `docker-compose-staging.yml` 和 `docker-compose-prod.yml` 分别对应测试和生产全栈编排。

## 测试

```bash
./gradlew test

cd frontend
npm ci
npm run build
npm run check:design-tokens
npm run check:location-names
npm run check:syntax
npm run test:coverage
npm run test:e2e
```

后端 CI 运行 `./gradlew test`，覆盖单元、契约与集成边界。前端 CI 运行依赖安装、生产构建、设计令牌与多语言校验、语法检查、Vitest 覆盖率测试及 Playwright E2E。本地 Playwright 想复用系统 Chrome 时，把 `PLAYWRIGHT_CHROME_EXECUTABLE_PATH` 指向 Chrome 可执行文件。

## 多端契约

[`docs/openapi.yaml`](docs/openapi.yaml) 是从 Controller 请求/响应类型生成的 OpenAPI，作为 Android、iOS、小程序与后端之间的统一参考。鉴权、返回信封、错误语义、分页和命名约定见 [`docs/api-conventions.md`](docs/api-conventions.md)。

更新方式：

```bash
./gradlew generateOpenApi
./gradlew test checkOpenApi architectureCoverage jacocoTestReport
```

## 界面预览

Web 端在演示数据模式下的实际页面截图（桌面宽度 1440px）：首页、课表、成绩、二手交易和登录页，含浅色与深色。Android、iOS 与微信小程序的界面预览见各自仓库。

<p align="center">
  <img src="assets/screenshots/web-home-light.png" alt="Web 首页浅色" width="420" />
  <img src="assets/screenshots/web-home-dark.png" alt="Web 首页深色" width="420" />
</p>

<p align="center">
  <img src="assets/screenshots/web-schedule-light.png" alt="Web 课表" width="420" />
  <img src="assets/screenshots/web-grade-light.png" alt="Web 成绩查询" width="420" />
</p>

<p align="center">
  <img src="assets/screenshots/web-marketplace-light.png" alt="Web 二手交易" width="420" />
  <img src="assets/screenshots/web-login-light.png" alt="Web 登录页" width="420" />
</p>

## 客户端与官网

[官网](https://gdeiassistant.cn) · [Android](https://github.com/GdeiAssistant/GdeiAssistant-Android) · [iOS](https://github.com/GdeiAssistant/GdeiAssistant-iOS) · [微信小程序](https://github.com/GdeiAssistant/GdeiAssistant-WechatApp)

- 前端演示：<https://gdeiassistant.pages.dev>
- 后端健康检查：<https://gdeiassistant.azurewebsites.net/actuator/health>

开发和测试环境的示例账号请通过团队内部渠道获取，或在本地自行配置。**不要在公开仓库提交真实或可复用的测试凭据。**

## 法律、隐私与安全提示

- 本项目不代表学校官方服务，与学校无隶属关系。
- 面向用户的正式协议、隐私政策和功能风险提示，以应用内"关于/政策"页面为准。本 README 只讲维护和部署，不替代用户协议或隐私政策正文。
- 生产部署前，部署者需要自行确认：隐私处理方式、校园凭证管理、第三方服务依赖、日志脱敏、密钥管理、HTTPS 配置，以及商标与名称使用边界。
- 校园凭据只在服务端消费。客户端借阅和注销凭据放在 JSON 请求体里，不进 URL。

相关文档：

- [应用内关于与政策](https://gdeiassistant.pages.dev/about)
- [安全说明](SECURITY.md)
- [贡献说明](CONTRIBUTING.md)
- [商标使用说明](TRADEMARK.md)
- [第三方通知](THIRD_PARTY_NOTICES.md)

## 贡献

欢迎提 Issue 和 PR。开始之前请先读 [CONTRIBUTING.md](CONTRIBUTING.md) 和组织行为准则 [CODE_OF_CONDUCT.md](https://github.com/GdeiAssistant/.github/blob/main/CODE_OF_CONDUCT.md)。

安全漏洞**不要**开公开 Issue，按 [SECURITY.md](SECURITY.md) 里的方式私下报告。

## 许可证

[Apache License 2.0](LICENSE) · Copyright (c) 2016-2026 GdeiAssistant
