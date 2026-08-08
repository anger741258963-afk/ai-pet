#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="p0-flutter-ux-f1"

api() {
  local token="$1"
  shift
  command curl -fsS -H "Authorization: Bearer $token" "$@"
}

cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$PREFIX-%') OR u.device_id LIKE '$PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$PREFIX-%';
  " >/dev/null
}
trap '[[ "${CLEANUP:-1}" == 1 ]] && cleanup || true' EXIT

create_account() {
  local label="$1"
  local login pet
  login="$(command curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' \
    -d "{\"deviceId\":\"$PREFIX-$label-$(date +%s%N)\",\"nickname\":\"测试旅人\"}")"
  ACCOUNT_TOKEN="$(jq -r '.accessToken' <<<"$login")"
  local user_no
  user_no="$(jq -r '.userNo' <<<"$login")"
  pet="$(api "$ACCOUNT_TOKEN" -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' \
    -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"回声\"}")"
  ACCOUNT_PET="$(jq -r '.petNo' <<<"$pet")"
}

create_account owner
OWNER_TOKEN="$ACCOUNT_TOKEN"
OWNER_PET="$ACCOUNT_PET"
create_account stranger
STRANGER_TOKEN="$ACCOUNT_TOKEN"

first_memory="$(api "$OWNER_TOKEN" -X POST "$BASE_URL/pets/$OWNER_PET/diaries/first-memory")"
[[ "$(jq -r '.title' <<<"$first_memory")" == '我们认识的第一天' ]]

event="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/events/today")"
record_id="$(jq -r '.recordId' <<<"$event")"
option_id="$(jq -r '.options[0].optionId' <<<"$event")"
other_option="$(jq -r '.options[1].optionId' <<<"$event")"
[[ "$(jq -r '.options[0].enabled' <<<"$event")" == true ]]

questions=(
  '你现在在哪里？'
  '今天心情怎么样？'
  '最近发生了什么？'
  '你现在在做什么？'
  '小翎现在怎么样了？'
  '我们最近有什么共同回忆？'
  '你喜欢做什么？'
  '你想怎么称呼我？'
)

request_ids=()
replies=()
for index in "${!questions[@]}"; do
  request_id="ux-f1-chat-$index-$(date +%s%N)"
  request_ids+=("$request_id")
  response="$(api "$OWNER_TOKEN" -X POST "$BASE_URL/pets/$OWNER_PET/replies" \
    -H 'Content-Type: application/json' \
    -d "$(jq -nc --arg message "${questions[$index]}" --arg requestId "$request_id" '{message:$message,requestId:$requestId}')")"
  replies+=("$(jq -r '.reply' <<<"$response")")
done

[[ "${replies[0]}" == *"湖边小屋"* ]]
[[ "${replies[1]}" == *"心情"* ]]
[[ "${replies[2]}" == *"门外的蓝色微光"* ]]
[[ "${replies[3]}" == *"现在"* ]]
[[ "${replies[4]}" == *"小翎"* ]]
[[ "${replies[5]}" == *"我们认识的第一天"* ]]
[[ "${replies[6]}" == *"喜欢"* ]]
[[ "${replies[7]}" == *"测试旅人"* ]]
[[ "$(printf '%s\n' "${request_ids[@]}" | sort -u | wc -l | tr -d ' ')" == 8 ]]
[[ "$(printf '%s\n' "${replies[@]}" | sort -u | wc -l | tr -d ' ')" == 8 ]]
for reply in "${replies[@]}"; do
  [[ "$reply" != '我听见啦。先让我把这句话安静地收好。' ]]
done

choice_body="$(jq -nc --arg optionId "$option_id" --arg requestId 'ux-f1-event-choice' '{optionId:$optionId,requestId:$requestId}')"
first="$(api "$OWNER_TOKEN" -X POST "$BASE_URL/pets/$OWNER_PET/events/$record_id/choice" -H 'Content-Type: application/json' -d "$choice_body")"
memory_count_after_first="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE related_event_record_id=$record_id")"
[[ "$memory_count_after_first" -ge 1 ]]
repeat="$(api "$OWNER_TOKEN" -X POST "$BASE_URL/pets/$OWNER_PET/events/$record_id/choice" -H 'Content-Type: application/json' -d "$choice_body")"
[[ "$(jq -r '.event.status' <<<"$first")" == COMPLETED ]]
[[ "$(jq -r '.event.userChoice' <<<"$repeat")" == "$(jq -r '.event.userChoice' <<<"$first")" ]]

memory_count_after_repeat="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_memory WHERE related_event_record_id=$record_id")"
[[ "$memory_count_after_repeat" == "$memory_count_after_first" ]]

illegal_status="$(command curl -sS -o /tmp/p0-flutter-ux-f1-illegal.json -w '%{http_code}' \
  -H "Authorization: Bearer $OWNER_TOKEN" -H 'Content-Type: application/json' -X POST \
  "$BASE_URL/pets/$OWNER_PET/events/$record_id/choice" \
  -d "$(jq -nc --arg optionId "$other_option" --arg requestId 'ux-f1-illegal' '{optionId:$optionId,requestId:$requestId}')")"
[[ "$illegal_status" == 409 ]]

cross_status="$(command curl -sS -o /tmp/p0-flutter-ux-f1-cross.json -w '%{http_code}' \
  -H "Authorization: Bearer $STRANGER_TOKEN" -H 'Content-Type: application/json' -X POST \
  "$BASE_URL/pets/$OWNER_PET/events/$record_id/choice" -d "$choice_body")"
[[ "$cross_status" == 403 ]]

printf 'PASS P0-FLUTTER-UX-FIX-F1 real MySQL chat/event smoke\n'
