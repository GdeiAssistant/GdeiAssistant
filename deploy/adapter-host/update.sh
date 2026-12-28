#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
export GIT_TERMINAL_PROMPT=0
state=$(git rev-parse --git-path adapter-host-deployed)
exec 9>"$state.lock"
flock -n 9 || exit 0
[[ $(git branch --show-current) == master ]] || exit 1
[[ -z $(git status --porcelain) ]] || exit 1
git pull --quiet --ff-only origin master

# 只记录成功部署的版本，构建失败时下次重试。
head=$(git rev-parse HEAD)
if [[ -s $state ]] && git diff --quiet "$(cat "$state")" "$head" -- . ../../adapters/{common,zfsoft,qiangzhi,supwisdom}; then
  exit 0
fi
docker compose --parallel 1 up -d --build --wait --wait-timeout 120
printf '%s\n' "$head" > "$state"
docker image prune -f --filter label=org.gdei.adapter-host=true --filter until=168h
