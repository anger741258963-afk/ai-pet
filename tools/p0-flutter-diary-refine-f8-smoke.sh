#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
MYSQL="${MYSQL:-mysql -N -uroot}"
PREFIX="p0-flutter-diary-refine-f8"

cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN \`user\` u ON ae.user_id=u.id
      WHERE p.user_id IN (SELECT id FROM \`user\` WHERE device_id LIKE '$PREFIX-%') OR u.device_id LIKE '$PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM (SELECT id FROM \`user\` WHERE device_id LIKE '$PREFIX-%') AS doomed);
    DELETE FROM \`user\` WHERE device_id LIKE '$PREFIX-%';" >/dev/null
}

on_exit() {
  curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true
  [[ "${CLEANUP:-1}" == 1 ]] && cleanup || true
}
trap on_exit EXIT

api() { curl -fsS -H "Authorization: Bearer $TOKEN" "$@"; }
set_clock() { curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d "{\"now\":\"$1\"}" >/dev/null; }
must() { [[ "$1" == "$2" ]] || { printf 'FAIL %s: expected %s, got %s\n' "$3" "$2" "$1" >&2; exit 1; }; }

set_clock '2026-07-16T21:05:00+08:00'
login="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$PREFIX-$(date +%s%N)\",\"nickname\":\"日记验收\"}")"
TOKEN="$(jq -r '.accessToken' <<<"$login")"
USER_NO="$(jq -r '.userNo' <<<"$login")"
pet="$(api -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$USER_NO\",\"petType\":\"CAT\",\"name\":\"回声\",\"personality\":\"GENTLE\"}")"
PET_NO="$(jq -r '.petNo' <<<"$pet")"
PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"

first="$(api -X POST "$BASE_URL/pets/$PET_NO/diaries/first-memory")"
FIRST_DATE="$(jq -r '.diaryDate' <<<"$first")"
set_clock '2026-07-17T21:05:00+08:00'
second="$(api -X POST "$BASE_URL/pets/$PET_NO/diaries/first-memory")"
SECOND_DATE="$(jq -r '.diaryDate' <<<"$second")"
must "$FIRST_DATE" 2026-07-16 'first diary date'
must "$SECOND_DATE" 2026-07-17 'second diary date'

initial="$(api "$BASE_URL/pets/$PET_NO/diaries")"
must "$(jq '.items | length' <<<"$initial")" 2 'two real diaries'
must "$(jq -r '.items[0].diaryDate' <<<"$initial")" "$SECOND_DATE" 'stable newest first'
must "$(jq -r '.items[0].read' <<<"$initial")" false 'newest unread'
must "$(jq -r '.items[1].read' <<<"$initial")" false 'older unread'

detail="$(api "$BASE_URL/pets/$PET_NO/diaries/$FIRST_DATE")"
must "$(jq -r '.diaryId != null and .readAt != null' <<<"$detail")" true 'detail returns server read fields'
after_read="$(api "$BASE_URL/pets/$PET_NO/diaries")"
must "$(jq -r '.items[] | select(.diaryDate=="2026-07-16") | .read' <<<"$after_read")" true 'opened diary read'
must "$(jq -r '.items[] | select(.diaryDate=="2026-07-17") | .read' <<<"$after_read")" false 'other diary stays unread'
must "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary WHERE pet_id=$PET_ID AND is_read=1 AND read_at IS NOT NULL")" 1 'MySQL read persistence'

favorite="$(api -X PUT "$BASE_URL/pets/$PET_NO/diaries/$FIRST_DATE/favorite")"
must "$(jq -r '.favorite' <<<"$favorite")" true 'favorite set'
must "$(jq -r '.items[0].favorite' <<<"$(api "$BASE_URL/pets/$PET_NO/diaries/favorites")")" true 'favorite list sync'
unfavorite="$(api -X DELETE "$BASE_URL/pets/$PET_NO/diaries/$FIRST_DATE/favorite")"
must "$(jq -r '.favorite' <<<"$unfavorite")" false 'favorite removed'
must "$($MYSQL "$DB_NAME" -e "SELECT COUNT(*) FROM pet_diary_favorite WHERE pet_id=$PET_ID")" 0 'MySQL favorite cleanup'

printf 'PASS P0-FLUTTER-DIARY-REFINE-F8 real MySQL read/sort/favorite smoke\n'
