#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s14-xiaoling}"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

require_contains() { [[ "$1" == *"$2"* ]] || { printf 'FAIL %s: expected %s in %s\n' "$3" "$2" "$1" >&2; exit 1; }; }
require_absent() { [[ "$1" != *"$2"* ]] || { printf 'FAIL %s: unexpected %s in %s\n' "$3" "$2" "$1" >&2; exit 1; }; }
set_clock() { curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d "{\"now\":\"$1\"}" >/dev/null; }
cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%') OR u.device_id LIKE '$TEST_PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}
on_exit() { curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true; [[ "${CLEANUP:-0}" == "1" ]] && cleanup || true; }
trap on_exit EXIT

create_pet() {
  local label="$1" species="$2" name="$3"
  local user pet
  # Set the scenario clock before adoption so birth_time is not later than the diary under test.
  set_clock '2026-07-11T09:00:00+08:00'
  user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$TEST_PREFIX-$label-$(date +%Y%m%d%H%M%S%N)\",\"nickname\":\"S14旅人\"}")"
  AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
  local user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
  pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$user_no\",\"petType\":\"$species\",\"name\":\"$name\"}")"
  PET_NO="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}

reach_help_decision() {
  local d01_advice="$1"
  set_clock '2026-07-11T10:00:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$d01_advice\",\"requestId\":\"s14-d01\"}" >/dev/null
  set_clock '2026-07-11T12:01:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
  set_clock '2026-07-12T09:00:00+08:00'
  departure="$(curl -fsS "$BASE_URL/pets/$PET_NO/state")"
  require_contains "$departure" '去调查昨天留下的小脚印' 'D02 discovery departure'
  phase="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D02_INJURED_XIAOLING'")"
  [[ "$phase" == 'DISCOVERY_OUTING' ]] || { printf 'FAIL D02 discovery phase %s\n' "$phase" >&2; exit 1; }
  set_clock '2026-07-12T10:01:00+08:00'
  waiting="$(curl -fsS "$BASE_URL/pets/$PET_NO/state")"
  require_contains "$waiting" 'XIAOLING_HELP_DECISION' 'D02 pending decision'
  require_contains "$waiting" '受伤的小鸟' 'D02 discovery content'
}

run_case() {
  local label="$1" species="$2" d02_advice="$3" decision="$4" status="$5" location="$6" level="$7"
  create_pet "$label" "$species" "$label"
  reach_help_decision '可以去，但别走太远'
  reply="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$d02_advice\",\"requestId\":\"s14-$label-advice\"}")"
  require_contains "$reply" 'OUTING' "$label help action starts"
  set_clock '2026-07-12T11:02:00+08:00'
  returned="$(curl -fsS "$BASE_URL/pets/$PET_NO/state")"
  require_contains "$returned" 'HOME_IDLE_AFTER_EVENT' "$label returned home"
  row="$($MYSQL "$DB_NAME" -e "SELECT status,pet_decision,JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.npcStatus')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.npcLocation')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D02_INJURED_XIAOLING'")"
  require_contains "$row" "COMPLETED" "$label event completed"
  require_contains "$row" "$decision" "$label decision"
  require_contains "$row" "$status" "$label npc status"
  require_contains "$row" "$location" "$label npc location"
  relation="$($MYSQL "$DB_NAME" -e "SELECT npc_id,relationship_level FROM npc_relation WHERE pet_id=$PET_ID AND npc_id='XIAO_LING'")"
  require_contains "$relation" "XIAO_LING" "$label relation created"
  require_contains "$relation" "$level" "$label relation level"
  returns="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D02_FINAL_RETURN:%'")"
  [[ "$returns" == '1' ]] || { printf 'FAIL %s final return count %s\n' "$label" "$returns" >&2; exit 1; }
  fact="$(curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"小翎已经好了吗？\",\"requestId\":\"s14-$label-fact\"}")"
  require_absent "$fact" '已治愈' "$label no cure claim"
  set_clock '2026-07-12T21:05:00+08:00'
  diary="$(curl -fsS "$BASE_URL/pets/$PET_NO/diaries/2026-07-12")"
  require_contains "$diary" '小翎' "$label diary"
  require_absent "$diary" '狐狸' "$label diary no fox"
  require_absent "$diary" '魔法' "$label diary no magic"
  printf 'PASS %s\n' "$label"
  if [[ "$label" == "dog" ]]; then
    AUTH_B_TOKEN="$AUTH_TOKEN"; AUTH_B_PET="$PET_NO"; AUTH_B_ID="$PET_ID"
  fi
}

if [[ "${ONLY_CONCURRENCY:-0}" != "1" ]]; then
  run_case cat CAT '把它带回来照顾吧' RESCUE_HOME RECOVERING_AT_HOME LAKE_HOUSE 30
  run_case dog DOG '先给它留点水和吃的，别吓到它' HELP_AT_FOREST HELPING_AT_FOREST MIST_FOREST_EDGE 15
fi

run_concurrency_case() {
  create_pet concurrent CAT 并发小满
  set_clock '2026-07-11T10:00:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"可以去，但别走太远","requestId":"s14-concurrent-d01"}' >/dev/null
  set_clock '2026-07-11T12:01:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >/dev/null
  set_clock '2026-07-12T09:00:00+08:00'
  first="$(mktemp)"; second="$(mktemp)"
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$first" & one=$!
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$second" & two=$!
  wait "$one"; wait "$two"
  d02_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D02_INJURED_XIAOLING'")"
  departure_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D02_DISCOVERY_DEPARTURE:%'")"
  [[ "$d02_count" == 1 && "$departure_count" == 1 ]] || { printf 'FAIL concurrent D02 trigger %s/%s\n' "$d02_count" "$departure_count" >&2; exit 1; }
  set_clock '2026-07-12T10:01:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$first" & one=$!
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$second" & two=$!
  wait "$one"; wait "$two"
  discovery_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D02_DISCOVERY_RETURN:%'")"
  phase="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D02_INJURED_XIAOLING'")"
  [[ "$phase" == AWAITING_HELP_DECISION && "$discovery_count" == 1 ]] || { printf 'FAIL concurrent discovery %s/%s\n' "$phase" "$discovery_count" >&2; exit 1; }
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"把它带回来照顾吧","requestId":"s14-concurrent-advice"}' >"$first" & one=$!
  curl -fsS -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"把它带回来照顾吧","requestId":"s14-concurrent-advice"}' >"$second" & two=$!
  wait "$one"; wait "$two"
  user_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id='s14-concurrent-advice'")"
  advice_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_ADVICE' AND memory_status='ACTIVE'")"
  [[ "$user_count" == 1 && "$advice_count" == 1 ]] || { printf 'FAIL concurrent advice %s/%s\n' "$user_count" "$advice_count" >&2; exit 1; }
  set_clock '2026-07-12T11:02:00+08:00'
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$first" & one=$!
  curl -fsS "$BASE_URL/pets/$PET_NO/state" >"$second" & two=$!
  wait "$one"; wait "$two"
  final_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D02_FINAL_RETURN:%'")"
  relation="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*),COALESCE(MAX(relationship_level),0) FROM npc_relation WHERE pet_id=$PET_ID AND npc_id='XIAO_LING'")"
  experience="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D02_INJURED_XIAOLING')")"
  [[ "$final_count" == 1 && "$relation" == $'1\t30' && "$experience" == 1 ]] || { printf 'FAIL concurrent final %s/%s/%s\n' "$final_count" "$relation" "$experience" >&2; exit 1; }
  printf 'PASS D02 real MySQL concurrency\n'
}

run_concurrency_case
if [[ "${ONLY_CONCURRENCY:-0}" == "1" ]]; then exit 0; fi

run_authorization_case() {
  # The preceding dog case is B and has a completed D02 relation; retain its identifiers before creating A.
  local b_token="$AUTH_B_TOKEN" b_pet="$AUTH_B_PET" b_id="$AUTH_B_ID" before after code
  before="$($MYSQL "$DB_NAME" -e "SELECT (SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$b_id),(SELECT COUNT(*) FROM npc_relation WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_state WHERE pet_id=$b_id)")"
  create_pet auth-a CAT 小满
  local a_token="$AUTH_TOKEN" a_pet="$PET_NO"
  command curl -fsS -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$a_pet/state" >/dev/null
  command curl -fsS -H "Authorization: Bearer $b_token" "$BASE_URL/pets/$b_pet/state" >/dev/null
  for path in "state" "chat/history" "events/today" "diaries" "diaries/2026-07-12" "advance" "memories" "npc-relations"; do
    if [[ "$path" == "advance" ]]; then code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/$path" -H 'Content-Type: application/json' -d '{"minutes":1}')";
    elif [[ "$path" == "events/today" || "$path" == "state" || "$path" == "chat/history" || "$path" == "diaries" || "$path" == "diaries/2026-07-12" ]]; then code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$b_pet/$path")";
    else code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$b_pet/$path")"; fi
    [[ "$code" == 403 || "$code" == 404 ]] || { printf 'FAIL authorization %s returned %s\n' "$path" "$code" >&2; exit 1; }
  done
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/replies" -H 'Content-Type: application/json' -d '{"message":"小翎怎么样了？","requestId":"s14-cross"}')"
  [[ "$code" == 403 ]] || { printf 'FAIL cross reply %s\n' "$code" >&2; exit 1; }
  [[ "$(command curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/pets/$b_pet/state")" == 401 ]] || exit 1
  [[ "$(command curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer forged.token.value' "$BASE_URL/pets/$b_pet/state")" == 401 ]] || exit 1
  after="$($MYSQL "$DB_NAME" -e "SELECT (SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$b_id),(SELECT COUNT(*) FROM npc_relation WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_state WHERE pet_id=$b_id)")"
  [[ "$before" == "$after" ]] || { printf 'FAIL authorization changed B data\n' >&2; exit 1; }
  printf 'PASS D02 ownership isolation\n'
}

run_authorization_case
printf 'PASS P0-M5 D02 xiaoling smoke\n'
