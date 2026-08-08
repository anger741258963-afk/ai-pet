#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s12-daily-diary}"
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

require_absent() {
  local value="$1" forbidden="$2" label="$3"
  if [[ "$value" == *"$forbidden"* ]]; then
    printf 'FAIL %s: forbidden %s in %s\n' "$label" "$forbidden" "$value" >&2
    exit 1
  fi
}

cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%') OR u.device_id LIKE '$TEST_PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}

on_exit() {
  curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true
  if [[ "${CLEANUP:-0}" == "1" ]]; then cleanup || true; fi
}
trap on_exit EXIT

set_clock() {
  curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d "{\"now\":\"$1\"}" >/dev/null
}

create_pet() {
  local label="$1" species="$2" name="$3"
  local device_id="$TEST_PREFIX-$label-$(date +%Y%m%d%H%M%S%N)"
  local user pet
  user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device_id\",\"nickname\":\"日记旅人\"}")"
  USER_NO="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
  AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
  pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$USER_NO\",\"petType\":\"$species\",\"name\":\"$name\"}")"
  PET_NO="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}

complete_outing() {
  local advice="$1" request_prefix="$2"
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
    -d "{\"message\":\"我今天要面试，有点紧张\",\"requestId\":\"$request_prefix-upcoming\"}" >/dev/null
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
    -d "{\"message\":\"$advice\",\"requestId\":\"$request_prefix-advice\"}" >/dev/null
  set_clock '2026-07-11T12:01:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
}

set_clock '2026-07-11T10:00:00+08:00'
create_pet careful CAT 小满
complete_outing '可以去，但别走太远' careful
next_event="$(curl -fsS "$BASE_URL/pets/$PET_NO/events/today")"
require_contains "$next_event" '"currentStage":"等待你的建议"' 'next event natural stage'
require_contains "$next_event" '"location":"湖边小屋"' 'next event natural location'
require_absent "$next_event" 'MIST_FOREST_EDGE' 'next event hides internal location code'
feedback="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"面试结束了，感觉还不错","requestId":"s12-careful-feedback"}')"
require_contains "$feedback" '松一口气' 'careful feedback'
require_absent "$feedback" '通过' 'careful feedback outcome'

set_clock '2026-07-11T20:59:00+08:00'
before="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries")"
require_absent "$before" '2026-07-11' 'before cutoff does not generate current day'
set_clock '2026-07-11T21:05:00+08:00'
first="$(mktemp)"; second="$(mktemp)"
curl -fsS "$BASE_URL/pets/$PET_NO/diaries" >"$first" & pid_a=$!
curl -fsS "$BASE_URL/pets/$PET_NO/diaries" >"$second" & pid_b=$!
wait "$pid_a"; wait "$pid_b"
# One concurrent request may correctly observe the committed safe PENDING template. Read once more for the terminal diary.
diary="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries")"
require_contains "$diary" '"generationStatus":"FALLBACK"' 'careful terminal template status'
require_contains "$diary" '"createdAt":' 'careful diary created time'
require_contains "$diary" '"read":false' 'careful diary unread marker'
careful_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=$PET_ID AND biz_date='2026-07-11'")"
[[ "$careful_count" == "1" ]] || { printf 'FAIL careful diary count %s\n' "$careful_count" >&2; exit 1; }
detail="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries/2026-07-11")"
read_flag="$($MYSQL "$DB_NAME" -e "SELECT is_read FROM pet_diary WHERE pet_id=$PET_ID AND biz_date='2026-07-11'")"
[[ "$read_flag" == "1" ]] || { printf 'FAIL careful diary read marker %s\n' "$read_flag" >&2; exit 1; }
after_read="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries")"
require_contains "$after_read" '"read":true' 'careful diary read list marker'
require_contains "$detail" 'generationStatus' 'careful detail'
require_contains "$detail" '树林边缘' 'careful diary forest edge'
require_contains "$detail" '小脚印' 'careful diary footprints'
require_contains "$detail" '淡淡的蓝光' 'careful diary blue light'
require_contains "$detail" '感觉还不错' 'careful diary interview feeling'
require_contains "$detail" '结果还要再等等' 'careful diary unresolved result'
require_contains "$detail" '"events":[{' 'careful structured event details'
require_contains "$detail" '"userAdvice":"可以去，但要小心"' 'careful natural user advice'
require_contains "$detail" '"location":"薄雾树林边缘"' 'careful natural location'
require_contains "$detail" '"newFacts":["到过薄雾树林边缘"' 'careful confirmed facts'
require_absent "$detail" 'VISITED_FOREST_EDGE' 'careful API hides internal fact codes'
require_absent "$detail" '蓝色羽毛' 'careful diary no feather'
require_absent "$detail" '狐狸' 'careful diary no fox'
require_absent "$detail" '受伤' 'careful diary no injury'
snapshot="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(related_event_ids,'$.factSnapshot.factCodes[0]')) FROM pet_diary WHERE pet_id=$PET_ID AND biz_date='2026-07-11'")"
require_contains "$snapshot" 'VISITED_FOREST_EDGE' 'careful snapshot fact source'

set_clock '2026-07-11T10:00:00+08:00'
create_pet deep DOG 来福
$MYSQL "$DB_NAME" -e "UPDATE pet_state SET personality_json=JSON_OBJECT('CURIOSITY',90,'COURAGE',80,'CAUTION',30,'ATTACHMENT',50) WHERE pet_id=$PET_ID"
complete_outing '随你决定' deep
offer="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' \
  -d '{"message":"我拿到offer了","requestId":"s12-deep-offer"}')"
require_contains "$offer" '通过' 'deep offer acknowledgement'
set_clock '2026-07-11T21:05:00+08:00'
deep_diary="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries")"
deep_detail="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries/2026-07-11")"
require_contains "$deep_detail" '蓝色羽毛' 'deep diary feather'
require_contains "$deep_detail" '翅膀' 'deep diary wing sound'
require_contains "$deep_detail" 'offer' 'deep diary offer'
require_contains "$deep_detail" '"events":[{' 'deep structured event details'
require_contains "$deep_detail" '"newFacts"' 'deep confirmed facts'
require_absent "$deep_detail" 'FOUND_BLUE_FEATHER' 'deep API hides internal fact codes'
require_absent "$deep_detail" '狐狸' 'deep diary no fox'
require_absent "$deep_detail" '受伤' 'deep diary no injury'
deep_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=$PET_ID AND biz_date='2026-07-11'")"
[[ "$deep_count" == "1" ]] || { printf 'FAIL deep diary count %s\n' "$deep_count" >&2; exit 1; }

printf 'PASS P0-M4C daily diary smoke (template mode)\n'
