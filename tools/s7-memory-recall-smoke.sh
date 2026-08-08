#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s7-memory-recall}"
CLEANUP="${CLEANUP:-0}"
DEVICE_ID="$TEST_PREFIX-$(date +%Y%m%d%H%M%S)"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

cleanup_test_data() {
  if [[ "$CLEANUP" != "1" ]]; then
    return
  fi

  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae
    LEFT JOIN pet p ON ae.pet_id = p.id
    LEFT JOIN user u_by_pet ON p.user_id = u_by_pet.id
    LEFT JOIN user u ON ae.user_id = u.id
    WHERE u.device_id LIKE '$TEST_PREFIX-%'
       OR u_by_pet.device_id LIKE '$TEST_PREFIX-%';
    DELETE FROM pet
    WHERE user_id IN (
      SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%'
    );
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}

on_exit() {
  curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true
  cleanup_test_data || true
}

trap on_exit EXIT

require_contains() {
  local value="$1"
  local expected="$2"
  local label="$3"
  if [[ "$value" != *"$expected"* ]]; then
    printf 'FAIL %s: expected %s in %s\n' "$label" "$expected" "$value" >&2
    exit 1
  fi
}

curl -fsS -X POST "$BASE_URL/dev/clock" \
  -H 'Content-Type: application/json' \
  -d '{"now":"2026-07-11T10:00:00+08:00"}' >/dev/null

user="$(curl -fsS -X POST "$BASE_URL/auth/device" \
  -H 'Content-Type: application/json' \
  -d "{\"deviceId\":\"$DEVICE_ID\",\"nickname\":\"M2B旅人\"}")"
user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"

pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" \
  -H 'Content-Type: application/json' \
  -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"记星\"}")"
pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
pet_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$pet_no'")"

reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" \
  -H 'Content-Type: application/json' \
  -d '{"message":"我明天要面试，有点紧张。"}')"
require_contains "$reply" '"memoryCreated":true' "memoryCreated"

memory_row="$($MYSQL "$DB_NAME" -e "
  SELECT memory_type, memory_status, JSON_UNQUOTE(JSON_EXTRACT(structured_content, '$.eventDate')), recall_count
  FROM pet_memory
  WHERE pet_id=$pet_id AND dedup_key='USER_UPCOMING_EVENT:JOB_INTERVIEW'
  ORDER BY id DESC LIMIT 1")"
require_contains "$memory_row" "USER_UPCOMING_EVENT" "memory type"
require_contains "$memory_row" "ACTIVE" "memory status"
require_contains "$memory_row" "2026-07-12" "event date"

today_state="$(curl -fsS "$BASE_URL/pets/$pet_no/state")"
if [[ "$today_state" == *'"proactiveMessage":'* && "$today_state" != *'"proactiveMessage":null'* ]]; then
  printf 'FAIL today should not have proactiveMessage: %s\n' "$today_state" >&2
  exit 1
fi

curl -fsS -X POST "$BASE_URL/dev/clock" \
  -H 'Content-Type: application/json' \
  -d '{"now":"2026-07-12T08:10:00+08:00"}' >/dev/null

next_a="$(mktemp)"
next_b="$(mktemp)"
curl -fsS "$BASE_URL/pets/$pet_no/state" >"$next_a" &
pid_a=$!
curl -fsS "$BASE_URL/pets/$pet_no/state" >"$next_b" &
pid_b=$!
wait "$pid_a"
wait "$pid_b"
next_state="$(cat "$next_a")"
next_state_b="$(cat "$next_b")"
combined_next_state="$next_state $next_state_b"
require_contains "$combined_next_state" '"proactiveMessage":' "proactive state"
require_contains "$combined_next_state" '面试' "proactive text"

history="$(curl -fsS "$BASE_URL/pets/$pet_no/chat/history")"
require_contains "$history" '"messageType":"PROACTIVE"' "history proactive"
proactive_count="$(mysql -N -uroot "$DB_NAME" -e "
  SELECT COUNT(*) FROM pet_chat_message
  WHERE pet_id=$pet_id AND message_type='PROACTIVE'")"
if [[ "$proactive_count" != "1" ]]; then
  printf 'FAIL proactive message count expected 1, got %s\n' "$proactive_count" >&2
  exit 1
fi

repeat_state="$(curl -fsS "$BASE_URL/pets/$pet_no/state")"
if [[ "$repeat_state" == *'"proactiveMessage":'* && "$repeat_state" != *'"proactiveMessage":null'* ]]; then
  printf 'FAIL repeated state should not create proactiveMessage: %s\n' "$repeat_state" >&2
  exit 1
fi

recall_count="$($MYSQL "$DB_NAME" -e "
  SELECT recall_count FROM pet_memory
  WHERE pet_id=$pet_id AND dedup_key='USER_UPCOMING_EVENT:JOB_INTERVIEW'
  ORDER BY id DESC LIMIT 1")"
if [[ "$recall_count" != "1" ]]; then
  printf 'FAIL recall_count expected 1, got %s\n' "$recall_count" >&2
  exit 1
fi

printf 'reply: %s\n' "$reply"
printf 'next_state: %s\n' "$next_state"
printf 'history: %s\n' "$history"
printf 'PASS P0-M2B memory recall smoke\n'
