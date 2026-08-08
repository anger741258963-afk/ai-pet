#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
DB_NAME="${DB_NAME:-ai_pet}"
DB_USERNAME="${DB_USERNAME:-root}"
DB_PASSWORD="${DB_PASSWORD:-}"
DB_URL="${DB_URL:-jdbc:mysql://127.0.0.1:3306/$DB_NAME?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai}"
mysql_args=(-u"$DB_USERNAME")
if [[ -n "$DB_PASSWORD" ]]; then mysql_args+=(-p"$DB_PASSWORD"); fi

mysql "${mysql_args[@]}" -e "CREATE DATABASE IF NOT EXISTS \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
mysql "${mysql_args[@]}" "$DB_NAME" < "$ROOT_DIR/docs/ddl.sql"
mysql "${mysql_args[@]}" "$DB_NAME" < "$ROOT_DIR/docs/db/migration/V004__p0_push_server_core.sql"
mysql "${mysql_args[@]}" "$DB_NAME" < "$ROOT_DIR/docs/db/migration/V005__p0_analytics_event_service.sql"

cd "$ROOT_DIR/server-java"
mvn -Danalytics.mysql.it=true -Danalytics.mysql.url="$DB_URL" -Danalytics.mysql.username="$DB_USERNAME" -Danalytics.mysql.password="$DB_PASSWORD" -Dtest=AnalyticsMySqlIT test
