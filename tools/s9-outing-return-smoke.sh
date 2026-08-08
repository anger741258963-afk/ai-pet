#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s9-outing-return}"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

require_contains() {
  local value="$1" expected="$2" label="$3"
  if [[ "$value" != *"$expected"* ]]; then
    printf 'FAIL %s: expected %s in %s\n' "$label" "$expected" "$value" >&2
    exit 1
  fi
}

cleanup_test_data() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id = p.id LEFT JOIN user u ON ae.user_id = u.id
    WHERE u.device_id LIKE '$TEST_PREFIX-%' OR p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}

trap 'curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true; cleanup_test_data || true' EXIT

run_case() {
  local label="$1" species="$2" advice="$3" expected_decision="$4" expected_item="$5"
  local device_id="$TEST_PREFIX-$label-$(date +%Y%m%d%H%M%S)"
  curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' \
    -d '{"now":"2026-07-11T10:00:00+08:00"}' >/dev/null
  local user user_no pet pet_no pet_id event_id
  user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' \
    -d "{\"deviceId\":\"$device_id\",\"nickname\":\"S9旅人\"}")"
  user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
  AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
  pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' \
    -d "{\"userNo\":\"$user_no\",\"petType\":\"$species\",\"name\":\"归途\"}")"
  pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
  pet_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$pet_no'")"
  if [[ "$expected_decision" == "DEEP_EXPLORE" ]]; then
    $MYSQL "$DB_NAME" -e "UPDATE pet_state SET personality_json=JSON_OBJECT('CURIOSITY',90,'COURAGE',80,'CAUTION',30,'ATTACHMENT',50) WHERE pet_id=$pet_id"
  fi

  curl -fsS "$BASE_URL/pets/$pet_no/state" >/dev/null
  event_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet_event_record WHERE pet_id=$pet_id AND event_id='D01_FOREST_BLUE_LIGHT'")"
  local departure
  departure="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
    -d "{\"message\":\"$advice\",\"requestId\":\"s9-$label-advice\"}")"
  require_contains "$departure" '"lifeState":"OUTING"' "$label departure state"

  curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' \
    -d '{"now":"2026-07-11T12:01:00+08:00"}' >/dev/null
  local first second
  first="$(mktemp)"; second="$(mktemp)"
  curl -fsS "$BASE_URL/pets/$pet_no/state" >"$first" & local pid_a=$!
  curl -fsS "$BASE_URL/pets/$pet_no/state" >"$second" & local pid_b=$!
  wait "$pid_a"; wait "$pid_b"
  local state
  state="$(cat "$first")"
  require_contains "$state" 'HOME_IDLE_AFTER_EVENT' "$label return state"
  require_contains "$state" 'EVENT_RETURN' "$label return proactive"
  curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' \
    -d '{"now":"2026-07-11T12:02:00+08:00"}' >/dev/null
  local settled_state
  settled_state="$(curl -fsS "$BASE_URL/pets/$pet_no/state")"
  require_contains "$settled_state" '"status":"HOME_IDLE"' "$label settled home state"
  if [[ "$settled_state" == *'EVENT_RETURN'* ]]; then printf 'FAIL %s repeated return proactive: %s\n' "$label" "$settled_state" >&2; exit 1; fi

  local event_row return_count advice_count experience_count item_count history fox item_reply
  event_row="$($MYSQL "$DB_NAME" -e "SELECT status,pet_decision,JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.location')) FROM pet_event_record WHERE id=$event_id")"
  require_contains "$event_row" 'COMPLETED' "$label event complete"
  require_contains "$event_row" "$expected_decision" "$label stored decision"
  return_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$pet_id AND request_id='EVENT_RETURN:$event_id'")"
  [[ "$return_count" == "1" ]] || { printf 'FAIL %s return count %s\n' "$label" "$return_count" >&2; exit 1; }
  advice_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$pet_id AND related_event_record_id=$event_id AND memory_type='PET_ADVICE' AND memory_status='EXPIRED'")"
  [[ "$advice_count" == "1" ]] || { printf 'FAIL %s expired advice count %s\n' "$label" "$advice_count" >&2; exit 1; }
  experience_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$pet_id AND related_event_record_id=$event_id AND memory_type='PET_EXPERIENCE' AND memory_status='ACTIVE'")"
  [[ "$experience_count" == "1" ]] || { printf 'FAIL %s experience count %s\n' "$label" "$experience_count" >&2; exit 1; }
  item_count="$($MYSQL "$DB_NAME" -e "SELECT COALESCE(SUM(quantity),0) FROM pet_inventory WHERE pet_id=$pet_id AND item_id='BLUE_FEATHER'")"
  [[ "$item_count" == "$expected_item" ]] || { printf 'FAIL %s feather count %s\n' "$label" "$item_count" >&2; exit 1; }
  history="$(curl -fsS "$BASE_URL/pets/$pet_no/chat/history")"
  require_contains "$history" '我回来了' "$label history return"
  fox="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
    -d "{\"message\":\"你是不是见到狐狸了？\",\"requestId\":\"s9-$label-fox\"}")"
  require_contains "$fox" '没有' "$label fox denial"
  require_contains "$fox" '没有见到狐狸' "$label explicit fox denial"
  item_reply="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H 'Content-Type: application/json' \
    -d "{\"message\":\"你拿到了什么？\",\"requestId\":\"s9-$label-item\"}")"
  if [[ "$expected_item" == "1" ]]; then require_contains "$item_reply" '蓝色羽毛' "$label feather reply"; else require_contains "$item_reply" '没有' "$label no feather reply"; fi
  printf 'PASS %s: %s\n' "$label" "$state"
}

run_case careful CAT '可以去，但别走太远' CAREFUL_OBSERVE 0
run_case deep DOG '随你决定' DEEP_EXPLORE 1
printf 'PASS P0-M3B outing return smoke\n'
