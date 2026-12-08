#!/usr/bin/env bash
# 在服务器上构建：编译后端 jar、打包前端静态文件。只需 Java 17+、Maven、Node 20.11+。
# 不需要管理员权限；下载的依赖与缓存全部放在 deploy/native/run/ 下。
#
# 用法：./setup.sh          构建（首次或代码更新后）
#       ./setup.sh frontend 只重新构建前端
#       ./setup.sh backend  只重新构建后端
set -euo pipefail

BASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "$BASE_DIR/../.." && pwd)"
RUN_DIR="$BASE_DIR/run"
CACHE_DIR="$RUN_DIR/cache"
BACKEND_DIR="$REPO_DIR/back-end/fifteen-hundun"
FRONTEND_DIR="$REPO_DIR/front-end/hundun-front"
MAVEN_SETTINGS="$BACKEND_DIR/docker/settings.xml"

mkdir -p "$RUN_DIR" "$CACHE_DIR"

build_backend() {
  command -v mvn >/dev/null 2>&1 || { echo "缺少命令：mvn" >&2; exit 1; }
  java -version 2>&1 | head -1
  echo "== 构建后端（Maven 走阿里云镜像，本地仓库在 $CACHE_DIR/m2）=="
  ( cd "$BACKEND_DIR" && mvn -B -q -s "$MAVEN_SETTINGS" \
      -Dmaven.repo.local="$CACHE_DIR/m2" -DskipTests package )
  rm -f "$RUN_DIR/app.jar"
  cp "$BACKEND_DIR"/target/*.jar "$RUN_DIR/app.jar"
  echo "后端构建完成：$RUN_DIR/app.jar"
}

build_frontend() {
  command -v node >/dev/null 2>&1 || { echo "缺少命令：node（需要 20.11 及以上）" >&2; exit 1; }
  node --version
  echo "== 构建前端（npm 走国内镜像，缓存在 $CACHE_DIR/npm）=="
  local pnpm="npx --yes npm_config_registry=https://registry.npmmirror.com npm_config_cache=$CACHE_DIR/npm pnpm@10"
  ( cd "$FRONTEND_DIR" \
    && $pnpm install --frozen-lockfile --store-dir "$CACHE_DIR/pnpm-store" \
    && $pnpm build )
  rm -rf "$RUN_DIR/web"
  cp -r "$FRONTEND_DIR/dist" "$RUN_DIR/web"
  echo "前端构建完成：$RUN_DIR/web"
}

case "${1:-all}" in
  all) build_backend; build_frontend ;;
  backend) build_backend ;;
  frontend) build_frontend ;;
  *) sed -n '2,8p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac

echo "构建完成。接下来：./hundun-chat.sh start    然后用 ./hundun-chat.sh status 检查"
