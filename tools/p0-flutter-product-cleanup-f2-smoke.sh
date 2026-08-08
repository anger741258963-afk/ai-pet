#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="p0-flutter-cleanup-f2"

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
  local login user_no pet
  login="$(command curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' \
    -d "{\"deviceId\":\"$PREFIX-$label-$(date +%s%N)\",\"nickname\":\"\"}")"
  ACCOUNT_TOKEN="$(jq -r '.accessToken' <<<"$login")"
  user_no="$(jq -r '.userNo' <<<"$login")"
  pet="$(api "$ACCOUNT_TOKEN" -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' \
    -d "{\"userNo\":\"$user_no\",\"petType\":\"CAT\",\"name\":\"回声\",\"personality\":\"GENTLE\"}")"
  ACCOUNT_PET="$(jq -r '.petNo' <<<"$pet")"
}

create_account owner
OWNER_TOKEN="$ACCOUNT_TOKEN"
OWNER_PET="$ACCOUNT_PET"
create_account stranger
STRANGER_TOKEN="$ACCOUNT_TOKEN"

# A list read must never fabricate a diary.
before_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=(SELECT id FROM pet WHERE pet_no='$OWNER_PET')")"
initial_list="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries")"
after_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=(SELECT id FROM pet WHERE pet_no='$OWNER_PET')")"
[[ "$before_count" == 0 && "$after_count" == 0 ]]
[[ "$(jq '.items | length' <<<"$initial_list")" == 0 ]]

# Explicitly seed one real diary for persistence verification.
diary="$(api "$OWNER_TOKEN" -X POST "$BASE_URL/pets/$OWNER_PET/diaries/first-memory")"
diary_date="$(jq -r '.diaryDate' <<<"$diary")"
[[ -n "$diary_date" && "$diary_date" != null ]]

favorites="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/favorites")"
[[ "$(jq '.items | length' <<<"$favorites")" == 0 ]]

favorite="$(api "$OWNER_TOKEN" -X PUT "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date/favorite")"
repeat_favorite="$(api "$OWNER_TOKEN" -X PUT "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date/favorite")"
[[ "$(jq -r '.favorite' <<<"$favorite")" == true ]]
[[ "$(jq -r '.favorite' <<<"$repeat_favorite")" == true ]]
favorite_count="$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary_favorite f JOIN pet p ON p.id=f.pet_id WHERE p.pet_no='$OWNER_PET'")"
[[ "$favorite_count" == 1 ]]

favorites="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/favorites")"
detail="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date")"
[[ "$(jq '.items | length' <<<"$favorites")" == 1 ]]
[[ "$(jq -r '.items[0].favorite' <<<"$favorites")" == true ]]
[[ "$(jq -r '.favorite' <<<"$detail")" == true ]]

unfavorite="$(api "$OWNER_TOKEN" -X DELETE "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date/favorite")"
repeat_unfavorite="$(api "$OWNER_TOKEN" -X DELETE "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date/favorite")"
[[ "$(jq -r '.favorite' <<<"$unfavorite")" == false ]]
[[ "$(jq -r '.favorite' <<<"$repeat_unfavorite")" == false ]]
[[ "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary_favorite f JOIN pet p ON p.id=f.pet_id WHERE p.pet_no='$OWNER_PET'")" == 0 ]]
[[ "$(jq '.items | length' <<<"$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/favorites")")" == 0 ]]
[[ "$(jq -r '.favorite' <<<"$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date")")" == false ]]

cross_list_status="$(command curl -sS -o /tmp/p0-flutter-cleanup-f2-cross-list.json -w '%{http_code}' \
  -H "Authorization: Bearer $STRANGER_TOKEN" "$BASE_URL/pets/$OWNER_PET/diaries/favorites")"
cross_write_status="$(command curl -sS -o /tmp/p0-flutter-cleanup-f2-cross-write.json -w '%{http_code}' \
  -H "Authorization: Bearer $STRANGER_TOKEN" -X PUT "$BASE_URL/pets/$OWNER_PET/diaries/$diary_date/favorite")"
[[ "$cross_list_status" == 403 && "$cross_write_status" == 403 ]]

renamed="$(api "$OWNER_TOKEN" -X PATCH "$BASE_URL/pets/$OWNER_PET" -H 'Content-Type: application/json' -d '{"name":"星尘"}')"
pet="$(api "$OWNER_TOKEN" "$BASE_URL/pets/$OWNER_PET")"
[[ "$(jq -r '.name' <<<"$renamed")" == 星尘 ]]
[[ "$(jq -r '.name' <<<"$pet")" == 星尘 ]]
[[ -n "$(jq -r '.personality // empty' <<<"$pet")" ]]
[[ -n "$(jq -r '.createdAt // empty' <<<"$pet")" ]]

printf 'PASS P0-FLUTTER-PRODUCT-CLEANUP-F2 real MySQL favorites/pet smoke\n'
