#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
TEST_PREFIX="${TEST_PREFIX:-s7-smoke}"
DEVICE_ID="$TEST_PREFIX-$(date +%Y%m%d%H%M%S)"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }
cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN \`user\` u ON ae.user_id=u.id
    WHERE u.device_id LIKE '$TEST_PREFIX-%' OR p.user_id IN (SELECT id FROM \`user\` WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM pet WHERE user_id IN (SELECT id FROM \`user\` WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM \`user\` WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}
trap '[[ "${CLEANUP:-1}" == 1 ]] && cleanup || true' EXIT

status="$(curl -fsS "$BASE_URL/ai/status")"
user="$(curl -fsS -X POST "$BASE_URL/auth/device" \
  -H 'Content-Type: application/json' \
  -d "{\"deviceId\":\"$DEVICE_ID\",\"nickname\":\"S7旅人\"}")"
user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" \
  -H 'Content-Type: application/json' \
  -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"星野\"}")"
pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
event="$(curl -fsS "$BASE_URL/pets/$pet_no/events/today")"
record_id="$(printf '%s' "$event" | sed -n 's/.*"recordId":\([0-9]*\).*/\1/p')"
choice="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/events/$record_id/choice" \
  -H 'Content-Type: application/json' -d '{"optionId":"BE_CAREFUL"}')"
reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" \
  -H 'Content-Type: application/json' -d '{"message":"我明天要面试，有点紧张，别去太远。"}')"
history="$(curl -fsS "$BASE_URL/pets/$pet_no/chat/history")"
usage="$(curl -fsS "$BASE_URL/pets/$pet_no/ai-usage")"

printf 'ai_status: %s\n' "$status"
printf 'choice: %s\n' "$choice"
printf 'reply: %s\n' "$reply"
printf 'history: %s\n' "$history"
printf 'usage: %s\n' "$usage"
