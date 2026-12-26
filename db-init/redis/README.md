# Redis 在本项目中的用途说明

本项目 **不需要** 在初始化时预置任何 Key，所有 Redis 数据均由应用在运行时写入。以下为用途说明与可选运维示例。

## 用途概览

| 用途 | 说明 | 写入时机 |
|------|------|----------|
| **登录/会话** | 用户登录凭证、Session、Cookie 等（`UserCertificateDaoImpl`，键以 `cert:` 开头） | 用户登录后 |
| **适配器会话缓存** | 启用正方或强智学校时，加密后的上游会话 cookie 与入学年份，最长十分钟（`AdapterSessionCache`，两者的键均以 `cert:login:zfsoft:` 开头） | 登录、会话刷新 |
| **VerificationCode** | 验证码（如短信/邮箱验证码） | 发送验证码时 |
| **Request 限流** | 接口限流（`rate:request:` 键，按会话或 IP）和登录失败节流（`rate:login:` 键，按账号），由 `SlidingWindowRateLimiter` 维护；Redis 不可用时退回进程内存 | 请求到达时、登录失败时 |
| **ExportData** | 导出任务结果缓存 | 用户触发导出时 |
| **充值幂等** | 充值请求的幂等标记（`charge:idempotency` 开头） | 提交充值时 |

## 是否需要初始化脚本

- **不需要**。Redis 仅作为运行时缓存与会话存储，登录、限流、验证码等 Key 均由应用按需创建并设置 TTL。
- 各类键没有统一前缀。若希望清空所有 Key 做“干净启动”，可在确认无其他服务共用同一 Redis 实例的前提下执行（**慎用**）：

```bash
# 仅当 Redis 专用于本应用且确认无其他服务时使用
redis-cli FLUSHDB
```

## 连接与配置

应用通过 `src/main/resources/application.yml` 中的 `spring.data.redis.*` 配置连接 Redis。确保 Redis 已启动且地址、端口与密码配置一致即可，无需预先执行任何脚本。
