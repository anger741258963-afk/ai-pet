#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s8-outing-advice}"
DEVICE_ID="$TEST_PREFIX-$(date +%Y%m%d%H%M%S)"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

require_contains() {
  local value="$1"
  local expected="$2"
  local label="$3"
  if [[ "$value" != *"$expected"* ]]; then
    printf 'FAIL %s: expected %s in %s\n' "$label" "$expected" "$value" >&2
    exit 1
  fi
}

cleanup_test_data() {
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

curl -fsS -X POST "$BASE_URL/dev/clock" \
  -H 'Content-Type: application/json' \
  -d '{"now":"2026-07-11T10:00:00+08:00"}' >/dev/null

user="$(curl -fsS -X POST "$BASE_URL/auth/device" \
  -H 'Content-Type: application/json' \
  -d "{\"deviceId\":\"$DEVICE_ID\",\"nickname\":\"M3A旅人\"}")"
user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"

pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" \
  -H 'Content-Type: application/json' \
  -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"雾步\"}")"
pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
pet_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$pet_no'")"

state_a="$(mktemp)"
state_b="$(mktemp)"
curl -fsS "$BASE_URL/pets/$pet_no/state" >"$state_a" &
pid_a=$!
curl -fsS "$BASE_URL/pets/$pet_no/state" >"$state_b" &
pid_b=$!
wait "$pid_a"
wait "$pid_b"
state="$(cat "$state_a")"
require_contains "$state" '"pendingDecision":' "pending decision"
require_contains "$state" 'D01_FOREST_BLUE_LIGHT' "pending event"
require_contains "$state" '树林附近' "proposal content"

event_count="$($MYSQL "$DB_NAME" -e "
  SELECT COUNT(*) FROM pet_event_record
  WHERE pet_id=$pet_id AND event_id='D01_FOREST_BLUE_LIGHT' AND chapter_cycle=1")"
if [[ "$event_count" != "1" ]]; then
  printf 'FAIL expected one outing event, got %s\n' "$event_count" >&2
  exit 1
fi

event_id="$($MYSQL "$DB_NAME" -e "
  SELECT id FROM pet_event_record
  WHERE pet_id=$pet_id AND event_id='D01_FOREST_BLUE_LIGHT'
  ORDER BY id DESC LIMIT 1")"

request_id="s8-advice-fixed-request"
reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" \
  -H 'Content-Type: application/json' \
  -d "{\"message\":\"可以去，但别走太远\",\"requestId\":\"$request_id\"}")"
require_contains "$reply" '"memoryCreated":true' "advice memory"
require_contains "$reply" 'OUTING' "outing reply state"

repeat="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" \
  -H 'Content-Type: application/json' \
  -d "{\"message\":\"可以去，但别走太远\",\"requestId\":\"$request_id\"}")"
require_contains "$repeat" '"memoryCreated":false' "duplicate request"

db_state="$($MYSQL "$DB_NAME" -e "
  SELECT r.status, r.user_choice, r.pet_decision, s.current_status, s.current_location, s.current_action
  FROM pet_event_record r
  JOIN pet_state s ON s.pet_id = r.pet_id
  WHERE r.id=$event_id")"
require_contains "$db_state" "EXECUTING" "event executing"
require_contains "$db_state" "BE_CAREFUL" "Generic definition advice choice"
require_contains "$db_state" "CAREFUL_OBSERVE" "pet decision"
require_contains "$db_state" "OUTING" "pet state"
require_contains "$db_state" "MIST_FOREST" "outing location"
require_contains "$db_state" "WALK" "outing action"

advice_count="$($MYSQL "$DB_NAME" -e "
  SELECT COUNT(*) FROM pet_memory
  WHERE pet_id=$pet_id AND memory_type='PET_ADVICE'
    AND related_event_record_id=$event_id AND memory_status='ACTIVE'")"
if [[ "$advice_count" != "1" ]]; then
  printf 'FAIL expected one active PET_ADVICE, got %s\n' "$advice_count" >&2
  exit 1
fi

message_count="$($MYSQL "$DB_NAME" -e "
  SELECT COUNT(*) FROM pet_chat_message
  WHERE pet_id=$pet_id AND request_id='$request_id'")"
if [[ "$message_count" != "1" ]]; then
  printf 'FAIL expected one USER message for requestId, got %s\n' "$message_count" >&2
  exit 1
fi

outing_reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" \
  -H 'Content-Type: application/json' \
  -d '{"message":"你发现什么了吗？","requestId":"s8-outing-question"}')"
require_contains "$outing_reply" '我还在看' "outing fact protection"
if [[ "$outing_reply" == *'蓝光'* || "$outing_reply" == *'小鸟'* || "$outing_reply" == *'脚印'* ]]; then
  printf 'FAIL outing reply invented event result: %s\n' "$outing_reply" >&2
  exit 1
fi

printf 'state: %s\n' "$state"
printf 'reply: %s\n' "$reply"
printf 'repeat: %s\n' "$repeat"
printf 'outing_reply: %s\n' "$outing_reply"
printf 'PASS P0-M3A outing advice smoke\n'
