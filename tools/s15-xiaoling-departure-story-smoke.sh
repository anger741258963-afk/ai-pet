#!/usr/bin/env bash
set -euo pipefail

# P0-M6 D03 smoke: all assertions below query the real local MySQL database.
BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
TEST_PREFIX="${TEST_PREFIX:-s15-xiaoling}"
AUTH_TOKEN=""
PET_NO=""
PET_ID=""

api() { command curl -sS -H "Authorization: Bearer $AUTH_TOKEN" "$@"; }
must_have() { [[ "$1" == *"$2"* ]] || { printf 'FAIL %s: %s\n' "$3" "$1" >&2; exit 1; }; }
must_eq() { [[ "$1" == "$2" ]] || { printf 'FAIL %s: expected %s, got %s\n' "$3" "$2" "$1" >&2; exit 1; }; }
clock() { api -f -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d "{\"now\":\"$1\"}" >/dev/null; }
clean() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae JOIN \`user\` u ON u.id=ae.user_id WHERE u.device_id LIKE '$TEST_PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM (SELECT id FROM \`user\` WHERE device_id LIKE '$TEST_PREFIX-%') AS doomed_users);
    DELETE FROM \`user\` WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}
on_exit() { command curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true; [[ "${CLEANUP:-1}" == 1 ]] && clean || true; }
trap on_exit EXIT

create_pet() {
  local label="$1" species="$2"
  local login adopted user_no
  # Set the scenario clock before adoption so all tested business dates are valid pet-life dates.
  clock '2026-07-11T09:00:00+08:00'
  login="$(command curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$TEST_PREFIX-$label-$(date +%s)-$RANDOM\",\"nickname\":\"S15旅人\"}")"
  AUTH_TOKEN="$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<<"$login")"
  user_no="$(sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p' <<<"$login")"
  adopted="$(api -f -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$user_no\",\"petType\":\"$species\",\"name\":\"$label\"}")"
  PET_NO="$(sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p' <<<"$adopted")"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}

complete_d02() {
  local advice="$1"
  clock '2026-07-11T10:00:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  api -f -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"可以去，但别走太远","requestId":"s15-d01"}' >/dev/null
  clock '2026-07-11T12:01:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  clock '2026-07-12T09:00:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  clock '2026-07-12T10:01:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  api -f -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$advice\",\"requestId\":\"s15-d02\"}" >/dev/null
  clock '2026-07-12T11:02:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
}

reach_d03_decision() {
  clock '2026-07-14T09:00:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  clock '2026-07-14T10:01:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  local phase
  phase="$($MYSQL "$DB_NAME" -e "SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE'")"
  must_eq "$phase" 'AWAITING_DEPARTURE_DECISION' 'D03 awaiting decision'
}

assert_d03() {
  local result="$1" status="$2" location="$3" label="$4"
  local row advice experience completed diary relation state
  row="$($MYSQL "$DB_NAME" -e "SELECT status,JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.finalResult')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.xiaolingStatus')),JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.xiaolingLocation')) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE'")"
  must_have "$row" $'COMPLETED\tCOMPLETED' "$label completed"
  must_have "$row" "$result" "$label result"
  must_have "$row" "$status" "$label npc status"
  must_have "$row" "$location" "$label npc location"
  advice="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_ADVICE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE')")"
  experience="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE')")"
  completed="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D03_COMPLETED:%'")"
  state="$($MYSQL "$DB_NAME" -e "SELECT current_status,current_location FROM pet_state WHERE pet_id=$PET_ID")"
  must_eq "$advice" 1 "$label advice count"; must_eq "$experience" 1 "$label experience count"; must_eq "$completed" 1 "$label completion message"
  must_have "$state" $'HOME_IDLE_AFTER_EVENT\tLAKE_HOUSE' "$label home state"
  clock '2026-07-14T21:05:00+08:00'; diary="$(api -f "$BASE_URL/pets/$PET_NO/diaries/2026-07-14")"; must_have "$diary" '小翎的选择' "$label diary"
  printf 'PASS %s\n' "$label"
}

assert_d03_fact_boundary() {
  local index=0 question reply usage
  for question in '小翎为什么总看树林' '小翎为什么想走' '小翎回树林了吗' '小翎现在在哪里' '它还住在我们家吗' '它住在小屋里面吗' '你有没有陪它回去' '你有没有送它回树林' '你有没有让它留下' '它以后还会回来吗' '它已经完全好了吗' '它还能飞了吗' '它还在恢复吗' '小翎是不是不喜欢我们了' '它为什么没有留下' '蓝色细线是什么' '淡蓝色的线在哪里' '那根线是小翎留下的吗' '是小翎制造了蓝光吗' '蓝光是不是小翎的魔法'; do
    index=$((index + 1))
    reply="$(api -f -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$question\",\"requestId\":\"s15-fact-$index\"}")"
    must_have "$reply" '"generationStatus":"FALLBACK"' "D03 fact $index stays deterministic"
  done
  usage="$(api -f "$BASE_URL/pets/$PET_NO/ai-usage")"
  must_have "$usage" '"requestCount":0' 'D03 facts provider call count'
  printf 'PASS D03 deterministic fact boundary (20 questions, provider calls 0)\n'
}

run_case() {
  local label="$1" d02="$2" d03="$3" result="$4" status="$5" location="$6"
  create_pet "$label" CAT; complete_d02 "$d02"; reach_d03_decision
  api -f -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$d03\",\"requestId\":\"s15-$label-advice\"}" >/dev/null
  clock '2026-07-14T11:02:00+08:00'; api -f "$BASE_URL/pets/$PET_NO/state" >/dev/null
  assert_d03 "$result" "$status" "$location" "$label"
}

run_concurrency() {
  printf 'CONCURRENT_D03_TRIGGER\n'; create_pet concurrent CAT; complete_d02 '把它带回来照顾吧'
  clock '2026-07-14T09:00:00+08:00'; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-a.json & a=$!; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-b.json & b=$!; wait "$a"; wait "$b"
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE'")" 1 'concurrent trigger event'
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D03_OBSERVATION_READY:%'")" 1 'concurrent trigger message'
  printf 'CONCURRENT_OBSERVATION_ADVANCE\n'; clock '2026-07-14T10:01:00+08:00'; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-a.json & a=$!; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-b.json & b=$!; wait "$a"; wait "$b"
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D03_ASK_USER:%'")" 1 'concurrent observation message'
  printf 'CONCURRENT_ADVICE_SUBMIT\n'; api -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"让它留在小屋附近","requestId":"s15-concurrent-advice"}' >/tmp/s15-a.json & a=$!; api -X POST "$BASE_URL/pets/$PET_NO/replies" -H 'Content-Type: application/json' -d '{"message":"陪它回树林","requestId":"s15-concurrent-advice"}' >/tmp/s15-b.json & b=$!; wait "$a"; wait "$b"
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_ADVICE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE')")" 1 'concurrent advice'
  printf 'CONCURRENT_DEPARTURE_SETTLEMENT\n'; clock '2026-07-14T11:02:00+08:00'; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-a.json & a=$!; api "$BASE_URL/pets/$PET_NO/state" >/tmp/s15-b.json & b=$!; wait "$a"; wait "$b"
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$PET_ID AND request_id LIKE 'D03_COMPLETED:%'")" 1 'concurrent settlement message'
  must_eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id=(SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id='D03_XIAOLING_DEPARTURE')")" 1 'concurrent settlement experience'
  printf 'PASS D03 real MySQL concurrency\n'
}

run_authorization() {
  local b_token="$AUTH_TOKEN" b_pet="$PET_NO" b_id="$PET_ID" a_token before after code path
  before="$($MYSQL "$DB_NAME" -e "SELECT (SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$b_id),(SELECT COUNT(*) FROM npc_relation WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),(SELECT current_status FROM pet_state WHERE pet_id=$b_id)")"
  create_pet auth-a DOG
  a_token="$AUTH_TOKEN"
  for path in "state" "events/today" "chat/history" "diaries" "diaries/2026-07-14" "progress"; do
    code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" "$BASE_URL/pets/$b_pet/$path")"
    [[ "$code" == 403 ]] || { printf 'FAIL D03 cross-user GET %s returned %s\n' "$path" "$code" >&2; exit 1; }
  done
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/replies" -H 'Content-Type: application/json' -d '{"message":"陪它回树林","requestId":"s15-cross-user","userId":999999}')"
  [[ "$code" == 403 ]] || { printf 'FAIL D03 cross-user reply returned %s\n' "$code" >&2; exit 1; }
  code="$(command curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $a_token" -X POST "$BASE_URL/pets/$b_pet/advance" -H 'Content-Type: application/json' -d '{"minutes":60}')"
  [[ "$code" == 403 ]] || { printf 'FAIL D03 cross-user advance returned %s\n' "$code" >&2; exit 1; }
  [[ "$(command curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/pets/$b_pet/state")" == 401 ]] || { printf 'FAIL D03 missing token\n' >&2; exit 1; }
  [[ "$(command curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer forged.token.value' "$BASE_URL/pets/$b_pet/state")" == 401 ]] || { printf 'FAIL D03 forged token\n' >&2; exit 1; }
  after="$($MYSQL "$DB_NAME" -e "SELECT (SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$b_id),(SELECT COUNT(*) FROM npc_relation WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_memory WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$b_id),(SELECT COUNT(*) FROM pet_diary WHERE pet_id=$b_id),(SELECT current_status FROM pet_state WHERE pet_id=$b_id)")"
  must_eq "$after" "$before" 'D03 cross-user requests do not change B data'
  printf 'PASS D03 ownership isolation\n'
}

if [[ "${ONLY_CONCURRENCY:-0}" != 1 ]]; then
  run_case return '把它带回来照顾吧' '陪它回树林' RETURN_TO_FOREST RETURNED_TO_FOREST FOREST_EDGE
  run_case stay '把它带回来照顾吧' '让它留在小屋附近' STAY_NEAR_LAKE_HOUSE STAYING_NEAR_HOME LAKE_HOUSE_OUTSIDE
  assert_d03_fact_boundary
  run_case recovery '先给它留点水和吃的，别吓到它' '再观察一段时间' CONTINUE_RECOVERY CONTINUING_RECOVERY MIST_FOREST_EDGE
  run_authorization
fi
run_concurrency
printf 'PASS P0-M6 D03 smoke\n'
