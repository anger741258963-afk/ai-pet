#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="${TEST_PREFIX:-s17-story-engine}"
AUTH_TOKEN=""
PET_NO=""
PET_ID=""

api() { command curl --fail-with-body -sS -H "Authorization: Bearer $AUTH_TOKEN" "$@"; }
need() { [[ "$1" == *"$2"* ]] || { printf 'FAIL %s: %s\n' "$3" "$1" >&2; exit 1; }; }
eq() { [[ "$1" == "$2" ]] || { printf 'FAIL %s: expected=%s actual=%s\n' "$3" "$2" "$1" >&2; exit 1; }; }
cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae JOIN \`user\` u ON u.id=ae.user_id WHERE u.device_id LIKE '$PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM (SELECT id FROM \`user\` WHERE device_id LIKE '$PREFIX-%') doomed);
    DELETE FROM \`user\` WHERE device_id LIKE '$PREFIX-%';
  " >/dev/null
}
on_exit() {
  command curl --fail-with-body -sS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true
  [[ "${CLEANUP:-1}" == 1 ]] && cleanup || true
}
trap on_exit EXIT

definition_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM story_definition WHERE story_code IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION') AND version=1 AND status='PUBLISHED'")"
eq "$definition_count" 4 'D01-D04 PUBLISHED v1'
printf 'PASS D01-D04 definitions are PUBLISHED v1\n'

if [[ "${ONLY_CONCURRENCY:-0}" == 1 ]]; then
  CLEANUP=0 ONLY_CONCURRENCY=1 TEST_PREFIX="$PREFIX" "$ROOT_DIR/tools/s16-blue-thread-investigation-smoke.sh"
  generic_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record r JOIN pet p ON p.id=r.pet_id JOIN \`user\` u ON u.id=p.user_id WHERE u.device_id LIKE '$PREFIX-%' AND r.event_id IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION') AND JSON_UNQUOTE(JSON_EXTRACT(r.structured_result_json,'$.engineType'))='GENERIC' AND JSON_EXTRACT(r.structured_result_json,'$.definitionVersion')=1")"
  [[ "$generic_count" -ge 4 ]] || { printf 'FAIL concurrency Generic evidence count=%s\n' "$generic_count" >&2; exit 1; }
  printf 'PASS S17 Generic concurrency-only mode\n'
  exit 0
fi

# S16 composes the real D01 -> D02 -> D03 -> D04 chain and its trigger/phase/advice/settlement races.
CLEANUP=0 TEST_PREFIX="$PREFIX" "$ROOT_DIR/tools/s16-blue-thread-investigation-smoke.sh"

device="$($MYSQL "$DB_NAME" -e "SELECT device_id FROM \`user\` WHERE device_id LIKE '$PREFIX-return-%' ORDER BY id DESC LIMIT 1")"
login="$(command curl --fail-with-body -sS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device\",\"nickname\":\"S17旅人\"}")"
AUTH_TOKEN="$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<<"$login")"
PET_NO="$($MYSQL "$DB_NAME" -e "SELECT p.pet_no FROM pet p JOIN \`user\` u ON u.id=p.user_id WHERE u.device_id='$device'")"
PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"

generic_rows="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION') AND status='COMPLETED' AND JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.engineType'))='GENERIC' AND JSON_EXTRACT(structured_result_json,'$.definitionVersion')=1 AND JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase'))='COMPLETED'")"
eq "$generic_rows" 4 'four completed Generic instances'

missing_results="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_event_record WHERE pet_id=$PET_ID AND event_id IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION') AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.finalResult')),'')=''")"
eq "$missing_results" 0 'four finalResult values'

duplicate_events="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM (SELECT event_id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION') GROUP BY event_id HAVING COUNT(*)<>1) duplicate_rows")"
eq "$duplicate_events" 0 'single instance per story'

duplicate_experience="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM (SELECT related_event_record_id FROM pet_memory WHERE pet_id=$PET_ID AND memory_type='PET_EXPERIENCE' AND related_event_record_id IN (SELECT id FROM pet_event_record WHERE pet_id=$PET_ID AND event_id IN ('D01_FOREST_BLUE_LIGHT','D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION')) GROUP BY related_event_record_id HAVING COUNT(*)<>1) duplicate_rows")"
eq "$duplicate_experience" 0 'one PET_EXPERIENCE per story'

provider_calls="$(api "$BASE_URL/pets/$PET_NO/ai-usage")"
need "$provider_calls" '"requestCount":0' 'story facts Provider=0'
printf 'PASS D01-D04 Generic records, results, idempotency and Provider=0\n'

# Published content is immutable; replaying the same publish is an idempotent no-op.
export VIRTUAL_PET_AUTH_SECRET="${VIRTUAL_PET_AUTH_SECRET:-0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef}"
export VIRTUAL_PET_AI_MODE=template
definition_file="$ROOT_DIR/server-java/src/main/resources/story-definitions/D04_BLUE_THREAD_INVESTIGATION.v1.json"
"$ROOT_DIR/tools/story-definition-publish.sh" "$definition_file" >/dev/null
"$ROOT_DIR/tools/story-definition-publish.sh" "$definition_file" >/dev/null
eq "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM story_definition WHERE story_code='D04_BLUE_THREAD_INVESTIGATION' AND version=1")" 1 'idempotent definition publish'

# TEST_GENERIC_STORY_V1 exercises a four-phase definition with no dedicated StoryService.
(cd "$ROOT_DIR/server-java" && mvn -q -Dtest=GenericStoryEngineTest test)
printf 'PASS TEST_GENERIC_STORY_V1 pure Generic execution test\n'

# A migration-time unbound fixture remains executable through its explicit Legacy adapter.
legacy_key="$PREFIX:legacy-d04:$PET_ID"
$MYSQL "$DB_NAME" -e "
  INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,user_choice,pet_decision,structured_result_json,ai_generation_status,idempotency_key)
  SELECT $PET_ID,id,'D04_BLUE_THREAD_INVESTIGATION',1,'CHAPTER_01',99,'EXECUTING','2026-07-17 08:00:00.000','OBSERVE_AND_MARK','DOCUMENT_WITHOUT_TOUCHING',JSON_OBJECT('storyCode','D04_BLUE_THREAD_INVESTIGATION','phase','INVESTIGATION_ACTION','isFinal',false),'FALLBACK','$legacy_key'
  FROM event_definition WHERE event_id='D04_BLUE_THREAD_INVESTIGATION' ORDER BY version DESC LIMIT 1;
  UPDATE pet_state SET current_status='OUTING',current_location='FOREST_EDGE',current_action='WALK',state_started_at='2026-07-17 08:00:00.000',state_expected_end_at='2026-07-17 09:00:00.000' WHERE pet_id=$PET_ID;
" >/dev/null
api -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-17T10:00:00+08:00"}' >/dev/null
api "$BASE_URL/pets/$PET_NO/state" >/dev/null
legacy_result="$($MYSQL "$DB_NAME" -e "SELECT CONCAT(status,':',JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.phase'))) FROM pet_event_record WHERE idempotency_key='$legacy_key'")"
eq "$legacy_result" 'COMPLETED:COMPLETED' 'D04 Legacy fixture completion'
printf 'PASS explicit Legacy fixture; Generic instances never route to Legacy\n'

printf 'PASS P0-M8 S17 story engine migration smoke\n'
