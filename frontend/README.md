# GdeiAssistant Frontend

GdeiAssistant Web 前端基于 Vue 3.5 + Vite 8 + Vue Router 5 + Vue I18n 11 + Tailwind CSS 4 + Reka UI 2 构建，负责 Web 端界面、路由、Mock/Remote 数据源切换、主题与 6 种语言展示。

## 环境要求

- Node.js `24.14.1`（见 `.nvmrc`）
- npm `11+`

## 安装与启动

```bash
npm ci
npm run dev
```

默认开发地址为 `http://localhost:5173`，Vite 通过 `vite.config.js` 将 `/api`（含 WebSocket）代理到 `DEV_BACKEND_PROXY_TARGET`（默认 `http://localhost:8080`）。

## 常用命令

```bash
npm run dev                  # 启动 Vite 开发服务器
npm run build                # 构建生产产物
npm run preview              # 本地预览生产构建产物
npm run test:unit            # 运行 Vitest 单元测试
npm run test:coverage        # 运行单元测试并校验覆盖率阈值
npm run test:e2e             # 运行 Playwright 端到端冒烟测试
npm run check:design-tokens  # 校验 design/tokens.json 生成产物同步
npm run check:location-names # 校验 6 种语言地点名称一致性
npm run check:syntax         # 检查 JS 语法
npm run lint                 # Biome 静态检查
```

本地运行 Playwright 时如需复用本机 Chrome，可设置 `PLAYWRIGHT_CHROME_EXECUTABLE_PATH` 环境变量指向 Chrome 可执行文件。

## 主题与国际化

- **外观**：浅色、深色和跟随系统，由 `src/theme.js` 管理，`public/theme.js` 在首屏渲染前恢复，避免闪烁。颜色来自生成的设计令牌，页面规则见 [`../docs/design.md`](../docs/design.md)。
- **字号与多语言**：支持 4 档字体缩放与 6 种语言实时切换（`zh-CN`、`zh-HK`、`zh-TW`、`en`、`ja`、`ko`），词条位于 `src/locales/`。

## 环境变量与数据源

- `VITE_APP_BASE_API`：后端 API 基地址，默认 `/api`
- `VITE_PE_EXTERNAL_URL`：体测等外链页面地址，可留空
- `localStorage.gdei_data_source_mode`：切换 `remote`（真实后端）与 `mock`（本地演示数据）

## 登录学校选择与课表周次

- 登录页通过 `src/composables/useSchoolPicker.js` 请求公开接口 `GET /api/schools`。只有列表中超过一所学校时才显示选择器；请求失败或只有默认学校时，登录请求不带 `schoolId`。
- 后端开放学校提交（`GET /api/school-submissions` 返回 `true`）时，登录页显示“没有我的学校？”（有选择器时在选择器旁，只有一所学校时单独显示），学生可提交教务系统网址。
- 演示学校（`demo`）不出现在选择器中。仅为 `experimental: true` 的学校显示实验性标记，登录遇到服务故障或超时时提示可通过手机应用免登录导入课表；`capabilities` 为空时提示只能登录。登录成功后只记住非默认学校（`localStorage` 键 `gdei_login_school`）。
- 登录返回 `SCHOOL_NOT_AVAILABLE` 时清除记忆、刷新学校列表并提示重新选择。
- 课表 `GET /api/schedule` 返回 `week: 0` 表示没有可用校历，`src/views/schedule/scheduleWeeks.js` 进入“全部周”视图：列出本学期全部课程，周选择器首项为“全部周”，不推算日期。

## 生产镜像与 Nginx

`nginx.conf` 提供静态资源并把 `/api`（含 WebSocket `/api/social/realtime`）代理到后端容器：

- 安全响应头：`Content-Security-Policy`、`X-Content-Type-Options`、`Referrer-Policy`、`X-Frame-Options`、`Permissions-Policy`。不设置 HSTS，请在终止 TLS 的网关配置，见 [`../docs/environment-matrix.md`](../docs/environment-matrix.md)。
- 缓存：`/assets/` 为 `public, max-age=31536000, immutable`；`/index.html` 和 `/theme.js` 为 `no-cache`。
- 上传体积上限 `client_max_body_size 50m`。

## 目录结构

- `src/api`：后端接口封装
- `src/services`：业务服务与数据源适配
- `src/views`：功能页面视图
- `src/components`：通用 UI 与社区组件
- `src/layout`：应用壳层、顶部导航与手机端底部标签栏
- `src/locales`：6 种语言国际化词条。`zh-HK` 使用粤语
- `src/styles`：包含自动生成的 `design-tokens.generated.css`
- `tests` / `test`：Vitest 单元测试与测试夹具
- `e2e`：Playwright 端到端测试用例

## CI 基线

`frontend-ci.yml` 默认依次执行：`npm ci`、`npm run build`、`npm run check:design-tokens`、`npm run check:location-names`、`npm run check:syntax`、`npm run lint`、`npm run test:coverage` 以及 `npm run test:e2e`。
