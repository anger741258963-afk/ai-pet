#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="${TEST_PREFIX:-s16-blue-thread}"
AUTH_TOKEN=""; PET_NO=""; PET_ID=""
api() { command curl -fsS -H "Authorization: Bearer $AUTH_TOKEN" "$@"; }
clock() { api -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d "{\"now\":\"$1\"}" >/dev/null; }
need() { [[ "$1" == *"$2"* ]] || { printf 'FAIL %s: %s\n' "$3" "$1" >&2; exit 1; }; }
cleanup() {
  $MYSQL "$DB_NAME" -e "DELETE ae FROM analytics_event ae JOIN \`user\` u ON u.id=ae.user_id WHERE u.device_id LIKE '$PREFIX-%'; DELETE FROM pet WHERE user_id IN (SELECT id FROM (SELECT id FROM \`user\` WHERE device_id LIKE '$PREFIX-%') AS doomed); DELETE FROM \`user\` WHERE device_id LIKE '$PREFIX-%';" >/dev/null
}
trap 'command curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true; [[ "${CLEANUP:-1}" == 1 ]] && cleanup || true' EXIT

# Reuse S15 to create three real D03-completed histories; it intentionally keeps them for this script.
CLEANUP=0 TEST_PREFIX="$PREFIX" "$ROOT_DIR/tools/s15-xiaoling-departure-story-smoke.sh" >/dev/null

login_existing() {
  local label="$1" device login
  device="$($MYSQL "$DB_NAME" -e "SELECT device_id FROM \`user\` WHERE device_id LIKE '$PREFIX-$label-%' ORDER BY id DESC LIMIT 1")"
  login="$(command curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device\",\"nickname\":\"S16旅人\"}")"
  AUTH_TOKEN="$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<<"$login")"
  PET_NO="$($MYSQL "$DB_NAME" -e "SELECT p.pet_no FROM pet p JOIN \`user\` u ON u.id=p.user_id WHERE u.device_id='$device'")"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}

run_case() {
  local label="$1" advice="$2" expected="$3"
  login_existing "$label"
  clock '2026-07-16T09:00:00+08:00'; api "$BASE_URL/pets/$PET_NO/state" >/dev/null
  clock '2026-07-16T10:01:00+08:00'; waiting="$(api "$BASE_URL/pets/$PET_NO/state")"; need "$waiting" 'BLUE_THREAD_INVESTIGATION_DECISION' "$label D04 pending"
  api -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$advice\",\"requestId\":\"s16-$label-advice\"}" >/dev/null
  clock '2026-07-16T11:02:00+08:00'; api "$BASE_URL/pets/$PET_NO/state" >/dev/null
  row="$($MYSQL "$DB_NAME" -e "SELECT status,JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.finalResult')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.relationshipDelta')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION'")"
  need "$row" $'COMPLETED\tCOMPLETED' "$label complete"; need "$row" "$expected" "$label result"; need "$row" $'\t0' "$label relationship delta"
  [[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION')")" == 1 ]] || exit 1
  [[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D04_COMPLETED:%'")" == 1 ]] || exit 1
  clock '2026-07-16T21:05:00+08:00'; diary="$(api "$BASE_URL/pets/$PET_NO/diaries/2026-07-16")"; need "$diary" '林边的淡蓝线索' "$label diary"
  printf 'PASS %s %s\n' "$label" "$expected"
}

concurrent_state() {
  local label="$1" one="/tmp/s16-${label}-1.json" two="/tmp/s16-${label}-2.json" s1 s2
  s1="$(command curl -sS -o "$one" -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" & echo $!)"
  wait "$s1" 2>/dev/null || true
  command curl -sS -o "$two" -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-${label}-status-2 &
  command curl -sS -o "$one" -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-${label}-status-1 &
  wait
  printf '%s %s %s\n' "$label" "$(cat /tmp/s16-${label}-status-1)" "$(cat /tmp/s16-${label}-status-2)"
}

run_concurrency() {
  login_existing concurrent
  local before_relation after_relation event phase advice experience completed diaries body1 body2 status1 status2
  before_relation="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*),COALESCE(MAX(relationship_level),0) FROM npc_relation WHERE pet_id=$PET_ID AND npc_id='XIAO_LING'")"
  printf 'CONCURRENT_D04_TRIGGER\n'
  clock '2026-07-16T09:00:00+08:00'
  command curl -sS -o /tmp/s16-trigger-1.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-trigger-status-1 &
  command curl -sS -o /tmp/s16-trigger-2.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-trigger-status-2 &
  wait
  status1="$(cat /tmp/s16-trigger-status-1)"; status2="$(cat /tmp/s16-trigger-status-2)"; body1="$(cat /tmp/s16-trigger-1.json)"; body2="$(cat /tmp/s16-trigger-2.json)"
  printf 'trigger status=%s/%s body=%s | %s\n' "$status1" "$status2" "$body1" "$body2"
  [[ "$status1" != 500 && "$status2" != 500 ]] || exit 1
  event="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION'")"; [[ "$event" == 1 ]] || exit 1
  [[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D04_CLUE_OBSERVED:%'")" == 1 ]] || exit 1
  printf 'CONCURRENT_CLUE_OBSERVATION_ADVANCE\n'
  clock '2026-07-16T10:01:00+08:00'
  command curl -sS -o /tmp/s16-observe-1.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-observe-status-1 &
  command curl -sS -o /tmp/s16-observe-2.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-observe-status-2 &
  wait
  status1="$(cat /tmp/s16-observe-status-1)"; status2="$(cat /tmp/s16-observe-status-2)"; printf 'observe status=%s/%s\n' "$status1" "$status2"; [[ "$status1" != 500 && "$status2" != 500 ]] || exit 1
  phase="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION'")"; [[ "$phase" == AWAITING_INVESTIGATION_DECISION ]] || exit 1
  [[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D04_ASK_INVESTIGATION:%'")" == 1 ]] || exit 1
  printf 'CONCURRENT_INVESTIGATION_ADVICE\n'
  command curl -sS -o /tmp/s16-advice-1.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"顺着线看看通向哪里","requestId":"s16-concurrent-advice"}' >/tmp/s16-advice-status-1 &
  command curl -sS -o /tmp/s16-advice-2.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"先别动它，让它保持原样","requestId":"s16-concurrent-advice-alt"}' >/tmp/s16-advice-status-2 &
  wait
  status1="$(cat /tmp/s16-advice-status-1)"; status2="$(cat /tmp/s16-advice-status-2)"; printf 'advice status=%s/%s body=%s | %s\n' "$status1" "$status2" "$(cat /tmp/s16-advice-1.json)" "$(cat /tmp/s16-advice-2.json)"; [[ "$status1" != 500 && "$status2" != 500 ]] || exit 1
  advice="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_ADVICE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION')")"; [[ "$advice" == 1 ]] || exit 1
  [[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D04_INVESTIGATION_STARTED:%'")" == 1 ]] || exit 1
  printf 'CONCURRENT_INVESTIGATION_SETTLEMENT\n'
  clock '2026-07-16T11:02:00+08:00'
  command curl -sS -o /tmp/s16-settle-1.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-settle-status-1 &
  command curl -sS -o /tmp/s16-settle-2.json -w '%{http_code}' -H "Authorization: Bearer $AUTH_TOKEN" "$BASE_URL/pets/$PET_NO/state" >/tmp/s16-settle-status-2 &
  wait
  status1="$(cat /tmp/s16-settle-status-1)"; status2="$(cat /tmp/s16-settle-status-2)"; printf 'settle status=%s/%s\n' "$status1" "$status2"; [[ "$status1" != 500 && "$status2" != 500 ]] || exit 1
  phase="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION'")"; [[ "$phase" == COMPLETED ]] || exit 1
  experience="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D04_BLUE_THREAD_INVESTIGATION')")"; completed="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D04_COMPLETED:%'")"; [[ "$experience" == 1 && "$completed" == 1 ]] || exit 1
  clock '2026-07-16T21:05:00+08:00'; api "$BASE_URL/pets/$PET_NO/diaries/2026-07-16" >/dev/null
  diaries="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=$PET_ID AND biz_date='2026-07-16'")"; [[ "$diaries" == 1 ]] || exit 1
  after_relation="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*),COALESCE(MAX(relationship_level),0) FROM npc_relation WHERE pet_id=$PET_ID AND npc_id='XIAO_LING'")"; [[ "$before_relation" == "$after_relation" ]] || exit 1
  printf 'PASS D04 real MySQL concurrency\n'
}

run_authorization() {
  local b_token="$AUTH_TOKEN" b_pet="$PET_NO" b_id="$PET_ID" b_event b_message before after a_login a_token code path
  b_event="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet_event_record WHERE pet_id=$b_id AND event_id='D04_BLUE_THREAD_INVESTIGATION'")"
  b_message="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet_chat_message WHERE pet_id=$b_id ORDER BY id DESC LIMIT 1")"
  before="$($MYSQL "$DB_NAME" -e "SELECT
    (SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE id=$b_event),
    (SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.finalResult')) FROM pet_event_record WHERE id=$b_event),
    (SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),
    (SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),
    (SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id AND memory_type='PET_ADVICE'),
    (SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id AND memory_type='PET_EXPERIENCE'),
    (SELECT COALESCE(GROUP_CONCAT(CONCAT(npc_id,':',relationship_level,':',relationship_status,':',COALESCE(CAST(relationship_memory_json AS CHAR),'{}')) ORDER BY npc_id),'NONE') FROM npc_relation WHERE pet_id=$b_id),
    (SELECT current_status FROM pet_state WHERE pet_id=$b_id)")"
  a_login="$(command curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$TEST_PREFIX-auth-a-$(date +%s%N)\",\"nickname\":\"A\"}")"; a_token="$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<<"$a_login")"
  for path in state events/today chat/history diaries diaries/2026-07-16 progress; do code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$b_pet/$path")"; [[ "$code" == 403 ]] || exit 1; done
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/replies" -H 'Content-Type: application/json' -d '{"message":"顺着线看看通向哪里","requestId":"s16-cross"}')"; [[ "$code" == 403 ]] || exit 1
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/advance" -H 'Content-Type: application/json' -d '{"minutes":60}')"; [[ "$code" == 403 ]] || exit 1
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/events/$b_event/choice" -H 'Content-Type: application/json' -d '{"optionId":"OBSERVE_AND_MARK"}')"; [[ "$code" == 403 ]] || exit 1
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$b_pet/chat/history?messageId=$b_message")"; [[ "$code" == 403 ]] || exit 1
  after="$($MYSQL "$DB_NAME" -e "SELECT
    (SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE id=$b_event),
    (SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.finalResult')) FROM pet_event_record WHERE id=$b_event),
    (SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),
    (SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),
    (SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id AND memory_type='PET_ADVICE'),
    (SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id AND memory_type='PET_EXPERIENCE'),
    (SELECT COALESCE(GROUP_CONCAT(CONCAT(npc_id,':',relationship_level,':',relationship_status,':',COALESCE(CAST(relationship_memory_json AS CHAR),'{}')) ORDER BY npc_id),'NONE') FROM npc_relation WHERE pet_id=$b_id),
    (SELECT current_status FROM pet_state WHERE pet_id=$b_id)")"; [[ "$before" == "$after" ]] || { printf 'FAIL D04 ownership snapshot changed\n' >&2; exit 1; }
  printf 'PASS D04 ownership isolation\n'
}

if [[ "${ONLY_CONCURRENCY:-0}" != 1 ]]; then
  run_case return '顺着线看看通向哪里' FOUND_FIBER_CLUSTER
  run_case stay '别碰它，先拍下来记住位置' DOCUMENTED_CLUE_SITE
  run_case recovery '先别动它，让它保持原样' LEFT_SITE_UNDISTURBED
  run_authorization
fi
run_concurrency
printf 'PASS P0-M7 D04 real MySQL smoke\n'
