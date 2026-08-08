#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DEVICE_ID="smoke-$(date +%Y%m%d%H%M%S)"

health="$(curl -fsS "$BASE_URL/health")"
user="$(curl -fsS -X POST "$BASE_URL/auth/device" \
  -H 'Content-Type: application/json' \
  -d "{\"deviceId\":\"$DEVICE_ID\",\"nickname\":\"冒烟旅人\"}")"
user_no="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" \
  -H 'Content-Type: application/json' \
  -d "{\"userNo\":\"$user_no\",\"petType\":\"DOG\",\"name\":\"团子\"}")"
pet_no="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
event="$(curl -fsS "$BASE_URL/pets/$pet_no/events/today")"
record_id="$(printf '%s' "$event" | sed -n 's/.*"recordId":\([0-9]*\).*/\1/p')"
result="$(curl -fsS -X POST "$BASE_URL/pets/$pet_no/events/$record_id/choice" \
  -H 'Content-Type: application/json' \
  -d '{"optionId":"BE_CAREFUL"}')"
progress="$(curl -fsS "$BASE_URL/pets/$pet_no/progress")"

printf 'health: %s\n' "$health"
printf 'pet: %s\n' "$pet"
printf 'choice: %s\n' "$result"
printf 'progress: %s\n' "$progress"
