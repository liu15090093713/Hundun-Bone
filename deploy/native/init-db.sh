#!/usr/bin/env bash
# 初始化数据库表结构：只在一个空的数据库上执行一次。
# 用的是仓库根目录下 deploy/schema.sql（只有表结构，没有数据）。
# 需要服务器上有 mysql 命令行客户端。
set -euo pipefail

BASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCHEMA="$BASE_DIR/../schema.sql"
ENV_FILE="$BASE_DIR/.env"

[[ -f "$ENV_FILE" ]] || { echo "缺少 $ENV_FILE" >&2; exit 1; }
# shellcheck disable=SC1090
set -a; source "$ENV_FILE"; set +a

DB_URL="${FIFTEEN_MYSQL_URL:-}"
DB_HOST="$(sed -E 's#^jdbc:mysql://([^:/]+).*#\1#' <<<"$DB_URL")"
DB_PORT="$(sed -E 's#^jdbc:mysql://[^:/]+:([0-9]+).*#\1#' <<<"$DB_URL")"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="$(sed -E 's#^jdbc:mysql://[^/]+/([^?]+).*#\1#' <<<"$DB_URL")"

command -v mysql >/dev/null 2>&1 || { echo "缺少命令：mysql（需要 mysql-client）" >&2; exit 1; }

echo "即将在 $DB_HOST:$DB_PORT 的数据库 $DB_NAME 中创建表。"
read -r -p "确认这个库是空的、专门给本论坛用的吗？(yes/N) " answer
[[ "$answer" == "yes" ]] || { echo "已取消"; exit 1; }

MYSQL_PWD="$DB_PASSWORD" mysql -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" "$DB_NAME" <"$SCHEMA"
echo "表结构已创建。"
