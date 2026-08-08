#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s10-user-event-followup}"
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

create_pet() {
  local suffix="$1"
  local species="$2"
  local device_id="$TEST_PREFIX-$suffix-$(date +%Y%m%d%H%M%S)"
  local user pet
  user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device_id\",\"nickname\":\"M4旅人\"}")"
  USER_NO="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
  AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
  pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$USER_NO\",\"petType\":\"$species\",\"name\":\"回声\"}")"
  PET_NO="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}

curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-11T10:00:00+08:00"}' >/dev/null
create_pet positive CAT
curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"我明天要面试，有点紧张","requestId":"s10-upcoming"}' >/dev/null
curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-12T08:10:00+08:00"}' >/dev/null
proactive="$(curl -fsS "$BASE_URL/pets/$PET_NO/state")"
require_contains "$proactive" 'MEMORY_RECALL' "next day proactive"
require_contains "$proactive" '面试' "next day interview recall"

feedback_id="s10-positive-feedback"
feedback="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d "{\"message\":\"面试结束了，感觉还不错\",\"requestId\":\"$feedback_id\"}")"
require_contains "$feedback" '松一口气' "positive feedback template"
if [[ "$feedback" == *'通过'* ]]; then printf 'FAIL positive feedback invented success: %s\n' "$feedback" >&2; exit 1; fi
repeat="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d "{\"message\":\"面试结束了，感觉还不错\",\"requestId\":\"$feedback_id\"}")"
require_contains "$repeat" '松一口气' "duplicate feedback reply"

upcoming="$($MYSQL "$DB_NAME" -e "SELECT memory_status,JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.eventStatus')),JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.outcome')) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='USER_UPCOMING_EVENT' AND subject='JOB_INTERVIEW'")"
require_contains "$upcoming" 'EXPIRED' "upcoming expired"
require_contains "$upcoming" 'COMPLETED' "upcoming event status"
require_contains "$upcoming" 'COMPLETED_POSITIVE' "positive outcome"
shared="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.outcome')),JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.confirmedSuccess')) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='SHARED_IMPORTANT_EVENT' AND subject='JOB_INTERVIEW'")"
require_contains "$shared" 'COMPLETED_POSITIVE' "shared positive outcome"
require_contains "$shared" 'false' "positive is not confirmed success"
shared_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='SHARED_IMPORTANT_EVENT' AND subject='JOB_INTERVIEW'")"
[[ "$shared_count" == "1" ]] || { printf 'FAIL shared event count %s\n' "$shared_count" >&2; exit 1; }
after_feedback="$(curl -fsS "$BASE_URL/pets/$PET_NO/state")"
if [[ "$after_feedback" == *'MEMORY_RECALL'* || "$after_feedback" == *'面试怎么样'* ]]; then printf 'FAIL resolved event repeated proactive: %s\n' "$after_feedback" >&2; exit 1; fi
recall="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"还记得我的面试吗？","requestId":"s10-positive-recall"}')"
require_contains "$recall" '感觉还不错' "accurate later recall"
if [[ "$recall" == *'已经通过'* ]]; then printf 'FAIL recall invented success: %s\n' "$recall" >&2; exit 1; fi

curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-11T10:00:00+08:00"}' >/dev/null
create_pet success DOG
curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"我明天要面试，有点紧张","requestId":"s10-offer-upcoming"}' >/dev/null
curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-12T08:10:00+08:00"}' >/dev/null
curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
offer="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"我拿到 offer 了","requestId":"s10-offer-feedback"}')"
require_contains "$offer" '通过' "offer success template"
confirmed="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.outcome')),JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.confirmedSuccess')) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='SHARED_IMPORTANT_EVENT' AND subject='JOB_INTERVIEW'")"
require_contains "$confirmed" 'SUCCEEDED' "offer outcome"
require_contains "$confirmed" 'true' "offer confirmed success"

printf 'PASS P0-M4A user event followup smoke\n'
