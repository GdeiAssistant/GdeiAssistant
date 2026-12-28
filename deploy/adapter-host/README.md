# 大陆适配器主机

正方、强智和树维共用学校认可的出口，Azure App Service 通过公网 HTTPS 调用。均未在真实校园验证。Funnel 会公开整个服务，匿名可查版本，业务请求依赖各自的 `X-Adapter-Token`。禁止记录请求头、正文和响应内容，限制日志访问。

## 准备主机

使用专用 Ubuntu 主机（1–2 vCPU、2 GB），安装 Git、curl、UFW、[Docker Engine](https://docs.docker.com/engine/install/ubuntu/) 28+、新版 Compose 插件和 [Tailscale](https://tailscale.com/docs/install/linux)。学校侧优先使用 HTTPS；只提供 HTTP 的学校，账号密码会以明文传输到学校。为 tailnet 启用 MagicDNS 和 HTTPS 证书，限定该节点的 Funnel 权限，配置仅管理员可用的 [Tailscale SSH](https://tailscale.com/docs/features/tailscale-ssh) 网络和 SSH 规则。

大陆网络访问 Docker Hub、PyPI 和 GitHub 可能很慢或失败。构建前先确认 `docker pull python:3.12-slim` 和 `git ls-remote https://github.com/FarmerChillax/new-school-sdk.git` 能完成，不通时先解决网络，不要改用来源不明的镜像。

从主机控制台执行，保留控制台直到另一个终端通过 Tailscale SSH 登录成功。云防火墙拒绝所有公网入站，UFW 确认 IPv6 同样受管，清除已有的入站放行规则。无需放行 SSH 或 HTTPS 端口。

```sh
sudo tailscale up --ssh
sudo ufw default deny incoming
sudo ufw enable
sudo ufw status verbose
```

[Docker 发布端口可能绕过 UFW](https://docs.docker.com/engine/network/packet-filtering-firewalls/#docker-and-ufw)，保持[回环绑定](https://docs.docker.com/engine/network/port-publishing/)。每个容器上限 640 MiB，串行构建以降低峰值。

## 首次启动

从仓库根目录进入部署目录，后续 Compose 命令均在此执行。用有 Docker 权限的部署用户操作，避免 shell 同名变量覆盖 `.env`。

```sh
cd deploy/adapter-host
(umask 077 && set -C && cat .env.example > .env)
chmod 600 .env
```

用安全编辑器填写三个独立随机令牌（各用密码管理器生成 32 字节随机值，编码为 64 位十六进制字符串）。各自的 `*_ALLOWED_HOSTS` 填英文逗号分隔的精确学校域名，建议限定端口，如 `campus.example.invalid:443`。留空拒绝所有学校。超时默认 15 秒。不要提交或打印 `.env`。

```sh
docker compose config --quiet
docker compose --parallel 1 up -d --build --wait --wait-timeout 120
docker compose ps
curl -fsS http://127.0.0.1:18001/healthz
curl -fsS http://127.0.0.1:18002/healthz
curl -fsS http://127.0.0.1:18003/healthz
```

## 发布和验证

先检查现有映射，使用没有其他发布的节点。三个服务都使用根路径下的 `/healthz` 和 `/v1/*`。用[独立 Funnel 端口](https://tailscale.com/docs/reference/tailscale-cli/funnel)保留路径，学校的 `path-prefix` 只用于上游教务系统。

```sh
sudo tailscale funnel status
sudo tailscale funnel --bg --https=443 http://127.0.0.1:18001
sudo tailscale funnel --bg --https=8443 http://127.0.0.1:18002
sudo tailscale funnel --bg --https=10000 http://127.0.0.1:18003
sudo tailscale funnel status
```

按提示完成首次授权，确认仅有以上三条公开映射。将下文的 `<node>.<tailnet>.ts.net` 替换为状态输出中的完整域名。等待 DNS 生效后，从 Azure 出口验证三个端口。

```sh
host='<node>.<tailnet>.ts.net'
for port in 443 8443 10000; do
  curl -fsS "https://$host:$port/healthz"
  curl -sS -o /dev/null -w '%{http_code}\n' -H 'Content-Type: application/json' \
    -d '{}' "https://$host:$port/v1/session"
done
```

三次健康检查都应返回 `status=ok`，正方显示 SDK 版本，强智和树维显示 `builtin-...`。无令牌 POST 均应返回 401。健康检查不访问学校。

## Azure 后端

把以下字段合并进 App Service 的 `SPRING_APPLICATION_JSON`，保留现有配置。分别在受保护的应用设置中填写同名令牌变量，保留 JSON 中的 Spring 占位符。

```json
{
  "campus": {
    "adapters": {
      "zfsoft": {
        "base-url": "https://<node>.<tailnet>.ts.net",
        "token": "${ZFSOFT_ADAPTER_TOKEN}"
      },
      "qiangzhi": {
        "base-url": "https://<node>.<tailnet>.ts.net:8443",
        "token": "${QIANGZHI_ADAPTER_TOKEN}"
      },
      "supwisdom": {
        "base-url": "https://<node>.<tailnet>.ts.net:10000",
        "token": "${SUPWISDOM_ADAPTER_TOKEN}"
      }
    }
  }
}
```

按[环境矩阵](../../docs/environment-matrix.md#多学校与正方适配器)配置 `campus.schools` 和字段加密，保留启用的 `gdei`。保存并重启后端，用获授权的测试账号分别验证登录。

## 更新与轮换

- 手动更新时在 `master` 执行 `git pull --ff-only origin master`，再执行上述 `docker compose --parallel 1 up -d --build --wait --wait-timeout 120` 并复查健康状态。
- 可选每日更新。专用干净检出需支持非交互只读拉取，在部署用户的 crontab 添加 `15 4 * * * /absolute/path/to/deploy/adapter-host/update.sh`。首次运行构建基线，随后只在部署目录或适配器有变更时构建，成功后清理带本套件标签且创建超过 7 天的悬空镜像。
- 令牌轮换时逐个服务操作。单令牌切换有短暂认证中断。在维护窗口更新 `.env`，执行 `docker compose up -d --force-recreate --wait zfsoft`（强智用 `qiangzhi`，树维用 `supwisdom`），立即同步 Azure 对应令牌并重启后端。复查健康、无令牌拒绝和后端登录。仅改 `.env` 也要手动重建容器。
