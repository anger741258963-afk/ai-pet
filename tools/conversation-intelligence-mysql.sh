#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
DB_USERNAME="${DB_USERNAME:-root}"
DB_PASSWORD="${DB_PASSWORD:-}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="virtualaipet_conversation_it_$$_$(date +%s)"
mysql_args=(--protocol=tcp -h"$DB_HOST" -P"$DB_PORT" -u"$DB_USERNAME")
if [[ -n "$DB_PASSWORD" ]]; then mysql_args+=(-p"$DB_PASSWORD"); fi

cleanup() {
  mysql "${mysql_args[@]}" -e "DROP DATABASE IF EXISTS \`$DB_NAME\`" >/dev/null 2>&1 || true
}
trap cleanup EXIT

mysql "${mysql_args[@]}" -e "CREATE DATABASE \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
# The canonical DDL documents `USE ai_pet`; strip only that bootstrap header so
# every integration run remains confined to this uniquely named temporary DB.
sed '/^CREATE DATABASE IF NOT EXISTS `ai_pet`$/,/;$/d; /^USE `ai_pet`;/d' "$PROJECT_DIR/docs/ddl.sql" \
  | mysql "${mysql_args[@]}" "$DB_NAME"
mysql "${mysql_args[@]}" "$DB_NAME" < "$PROJECT_DIR/docs/db/migration/V004__p0_push_server_core.sql"
mysql "${mysql_args[@]}" "$DB_NAME" < "$PROJECT_DIR/docs/db/migration/V005__p0_analytics_event_service.sql"

cd "$PROJECT_DIR/server-java"
DB_URL="jdbc:mysql://$DB_HOST:$DB_PORT/$DB_NAME?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai" \
DB_USERNAME="$DB_USERNAME" DB_PASSWORD="$DB_PASSWORD" \
mvn -q -Dconversation.mysql.it=true -Dtest=ConversationReliableActionMySqlIT test
