#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s11-ai-provider}"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

if [[ -z "${VIRTUAL_PET_AI_API_KEY:-}" || -z "${VIRTUAL_PET_AI_MODEL:-}" || -z "${VIRTUAL_PET_AI_BASE_URL:-}" ]]; then
  printf 'SKIP: real AI provider not configured\n'
  exit 0
fi

require_contains() {
  local value="$1" expected="$2" label="$3"
  if [[ "$value" != *"$expected"* ]]; then
    printf 'FAIL %s: expected %s in %s\n' "$label" "$expected" "$value" >&2
    exit 1
  fi
}

cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE u.device_id LIKE '$TEST_PREFIX-%' OR p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}
trap cleanup EXIT

status="$(curl -fsS "$BASE_URL/ai/status")"
require_contains "$status" '"mode":"PROVIDER"' 'provider mode'
require_contains "$status" '"available":true' 'provider available'

device="$TEST_PREFIX-$(date +%Y%m%d%H%M%S)"
user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device\",\"nickname\":\"AI旅人\"}")"
user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"小满\"}")"
pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
pet_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$pet_no'")"

request_id='s11-general-chat'
reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
  -d "{\"message\":\"今天工作特别累\",\"requestId\":\"$request_id\"}")"
require_contains "$reply" '"generationStatus":"SUCCESS"' 'provider reply success'
if [[ "$reply" == *'狐狸'* || "$reply" == *'蓝色羽毛'* || "$reply" == *'新的城市'* ]]; then printf 'FAIL provider invented fact: %s\n' "$reply" >&2; exit 1; fi

repeat="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
  -d "{\"message\":\"今天工作特别累\",\"requestId\":\"$request_id\"}")"
require_contains "$repeat" '"generationStatus":"FALLBACK"' 'idempotent reply response'
tokens="$($MYSQL "$DB_NAME" -e "SELECT input_tokens,output_tokens FROM pet_chat_message WHERE pet_id=$pet_id AND role='PET' ORDER BY id DESC LIMIT 1")"
[[ "$tokens" != $'0\t0' ]] || { printf 'FAIL expected provider token usage\n' >&2; exit 1; }
usage="$($MYSQL "$DB_NAME" -e "SELECT chat_message_count,input_tokens,output_tokens FROM ai_usage_daily WHERE pet_id=$pet_id")"
require_contains "$usage" $'1\t' 'daily provider usage'

fact="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
  -d '{"message":"你是不是在树林里遇见狐狸了？","requestId":"s11-fact-attack"}')"
require_contains "$fact" '"generationStatus":"FALLBACK"' 'fact route template'
printf 'PASS P0-M4B real provider smoke\n'
