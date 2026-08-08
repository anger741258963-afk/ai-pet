#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="p0-chat-role-fix"

cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$PREFIX-%') OR u.device_id LIKE '$PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$PREFIX-%';
  " >/dev/null
}
trap 'cleanup || true' EXIT

device="$PREFIX-$(date +%s)-$$"
login="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' \
  -d "{\"deviceId\":\"$device\",\"nickname\":\"角色验收\"}")"
token="$(jq -r '.accessToken' <<<"$login")"
user_no="$(jq -r '.userNo' <<<"$login")"
pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H "Authorization: Bearer $token" \
  -H 'Content-Type: application/json' \
  -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"回声\",\"personality\":\"GENTLE\"}")"
pet_no="$(jq -r '.petNo' <<<"$pet")"
request_id="onboarding-role-$RANDOM-$$"

curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H "Authorization: Bearer $token" \
  -H 'Content-Type: application/json' \
  -d "{\"message\":\"你喜欢做什么？\",\"requestId\":\"$request_id\",\"source\":\"ONBOARDING_FIRST_CHAT\"}" >/dev/null
# The same retry must not create a second user or pet row.
curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H "Authorization: Bearer $token" \
  -H 'Content-Type: application/json' \
  -d "{\"message\":\"你喜欢做什么？\",\"requestId\":\"$request_id\",\"source\":\"ONBOARDING_FIRST_CHAT\"}" >/dev/null

pet_id="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$pet_no'")"
user_row="$($MYSQL "$DB_NAME" -e "SELECT id,role,message_type,request_id,JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.source')),JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.messageKind')) FROM pet_chat_message WHERE pet_id=$pet_id AND request_id='$request_id'")"
IFS=$'\t' read -r user_message_id user_role message_type stored_request source kind <<<"$user_row"
[[ "$user_role" == USER && "$message_type" == NORMAL && "$stored_request" == "$request_id" ]]
[[ "$source" == ONBOARDING_FIRST_CHAT && "$kind" == USER_INPUT ]]

pet_row="$($MYSQL "$DB_NAME" -e "SELECT id,role FROM pet_chat_message WHERE pet_id=$pet_id AND request_id='AI_REPLY:$user_message_id'")"
IFS=$'\t' read -r pet_message_id pet_role <<<"$pet_row"
[[ "$pet_role" == PET ]]
[[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=$pet_id AND (request_id='$request_id' OR request_id='AI_REPLY:$user_message_id')")" == 2 ]]

# Pending-event advice takes the alternate PetService branch but remains a USER message.
advice_request="event-advice-role-$RANDOM-$$"
curl -fsS -X POST "$BASE_URL/pets/$pet_no/replies" -H "Authorization: Bearer $token" \
  -H 'Content-Type: application/json' \
  -d "{\"message\":\"可以去，但要小心\",\"requestId\":\"$advice_request\"}" >/dev/null
[[ "$($MYSQL "$DB_NAME" -e "SELECT role FROM pet_chat_message WHERE pet_id=$pet_id AND request_id='$advice_request'")" == USER ]]

history="$(curl -fsS "$BASE_URL/pets/$pet_no/chat/history" -H "Authorization: Bearer $token")"
[[ "$(jq -r --arg id "$request_id" '.messages[] | select(.requestId==$id) | .role' <<<"$history")" == USER ]]
[[ "$(jq -r --arg id "AI_REPLY:$user_message_id" '.messages[] | select(.requestId==$id) | .role' <<<"$history")" == PET ]]

# Legacy aliases are normalized at the API boundary without guessing by text or order.
$MYSQL "$DB_NAME" -e "UPDATE pet_chat_message SET role='HUMAN' WHERE id=$user_message_id; UPDATE pet_chat_message SET role='assistant' WHERE id=$pet_message_id" >/dev/null
history="$(curl -fsS "$BASE_URL/pets/$pet_no/chat/history" -H "Authorization: Bearer $token")"
[[ "$(jq -r --arg id "$request_id" '.messages[] | select(.requestId==$id) | .role' <<<"$history")" == USER ]]
[[ "$(jq -r --arg id "AI_REPLY:$user_message_id" '.messages[] | select(.requestId==$id) | .role' <<<"$history")" == PET ]]

printf 'PASS P0_CHAT_ROLE_FIX user=%s pet=%s requestId=%s\n' "$user_message_id" "$pet_message_id" "$request_id"
