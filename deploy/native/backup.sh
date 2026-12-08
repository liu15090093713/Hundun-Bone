#!/usr/bin/env bash
# 每日备份数据库：导出为 gzip 压缩的 SQL，保留最近 7 天。备份文件在 deploy/native/backups/。
#
# 手动执行：./backup.sh
# 定时执行（不需要管理员权限）：crontab -e，加入一行
#   0 4 * * * /home/wenzhan/work/hundunChat/deploy/native/backup.sh >> /home/wenzhan/work/hundunChat/deploy/native/backups/backup.log 2>&1
set -euo pipefail

BASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="$BASE_DIR/.env"
BACKUP_DIR="$BASE_DIR/backups"

[[ -f "$ENV_FILE" ]] || { echo "缺少 $ENV_FILE" >&2; exit 1; }
# shellcheck disable=SC1090
set -a; source "$ENV_FILE"; set +a

# 从 JDBC 地址里取出主机、端口、库名：jdbc:mysql://host:port/db?...
DB_URL="${FIFTEEN_MYSQL_URL:-}"
[[ -n "$DB_URL" ]] || { echo "FIFTEEN_MYSQL_URL 未配置" >&2; exit 1; }
DB_HOST="$(sed -E 's#^jdbc:mysql://([^:/]+).*#\1#' <<<"$DB_URL")"
DB_PORT="$(sed -E 's#^jdbc:mysql://[^:/]+:([0-9]+).*#\1#' <<<"$DB_URL")"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="$(sed -E 's#^jdbc:mysql://[^/]+/([^?]+).*#\1#' <<<"$DB_URL")"

command -v mysqldump >/dev/null 2>&1 || { echo "缺少命令：mysqldump（服务器上需要安装 mysql-client）" >&2; exit 1; }

mkdir -p "$BACKUP_DIR"
FILE="$BACKUP_DIR/${DB_NAME}-$(date +%F_%H%M).sql.gz"

# --single-transaction：InnoDB 表一致性快照，备份期间不锁表
MYSQL_PWD="$DB_PASSWORD" mysqldump -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" \
  --single-transaction --routines --no-tablespaces "$DB_NAME" | gzip >"$FILE"

# 只保留最近 7 天的备份
find "$BACKUP_DIR" -name "${DB_NAME}-*.sql.gz" -mtime +7 -delete
echo "$(date '+%F %T') 备份完成：$FILE ($(du -h "$FILE" | cut -f1))"
