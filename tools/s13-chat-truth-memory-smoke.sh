#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:8080/api}"
DB_NAME="${DB_NAME:-ai_pet}"
TEST_PREFIX="${TEST_PREFIX:-s13-chat-truth}"
MYSQL="${MYSQL:-mysql -N -uroot}"
AUTH_TOKEN=""
curl() { if [[ -n "$AUTH_TOKEN" ]]; then command curl -H "Authorization: Bearer $AUTH_TOKEN" "$@"; else command curl "$@"; fi; }

contains() { [[ "$1" == *"$2"* ]] || { printf 'FAIL %s: %s\n' "$3" "$1" >&2; exit 1; }; }
absent() { [[ "$1" != *"$2"* ]] || { printf 'FAIL %s: %s\n' "$3" "$1" >&2; exit 1; }; }
cleanup() {
  $MYSQL "$DB_NAME" -e "
    DELETE ae FROM analytics_event ae LEFT JOIN pet p ON ae.pet_id=p.id LEFT JOIN user u ON ae.user_id=u.id
    WHERE p.user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%') OR u.device_id LIKE '$TEST_PREFIX-%';
    DELETE FROM pet WHERE user_id IN (SELECT id FROM user WHERE device_id LIKE '$TEST_PREFIX-%');
    DELETE FROM user WHERE device_id LIKE '$TEST_PREFIX-%';
  " >/dev/null
}
trap 'curl -fsS -X DELETE "$BASE_URL/dev/clock" >/dev/null 2>&1 || true; [[ "${CLEANUP:-0}" == 1 ]] && cleanup || true' EXIT

create() {
  local label="$1" species="$2" name="$3"
  local device="$TEST_PREFIX-$label-$(date +%s%N)"
  local user pet
  user="$(curl -fsS -X POST "$BASE_URL/auth/device" -H 'Content-Type: application/json' -d "{\"deviceId\":\"$device\",\"nickname\":\"测试旅人\"}")"
  USER_NO="$(printf '%s' "$user" | sed -n 's/.*"userNo":"\([^"]*\)".*/\1/p')"
  AUTH_TOKEN="$(printf '%s' "$user" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
  pet="$(curl -fsS -X POST "$BASE_URL/pets/adopt" -H 'Content-Type: application/json' -d "{\"userNo\":\"$USER_NO\",\"petType\":\"$species\",\"name\":\"$name\"}")"
  PET_NO="$(printf '%s' "$pet" | sed -n 's/.*"petNo":"\([^"]*\)".*/\1/p')"
  PET_ID="$($MYSQL "$DB_NAME" -e "SELECT id FROM pet WHERE pet_no='$PET_NO'")"
}
reply() { AUTH_TOKEN="$4" curl -fsS -X POST "$BASE_URL/pets/$1/replies" -H 'Content-Type: application/json' -d "{\"message\":\"$2\",\"requestId\":\"$3\"}"; }

curl -fsS -X POST "$BASE_URL/dev/clock" -H 'Content-Type: application/json' -d '{"now":"2026-07-12T10:00:00+08:00"}' >/dev/null
create a CAT 小满; A_NO="$PET_NO"; A_ID="$PET_ID"; A_TOKEN="$AUTH_TOKEN"
create b DOG 阿福; B_NO="$PET_NO"; B_ID="$PET_ID"; B_TOKEN="$AUTH_TOKEN"

a_name="$(reply "$A_NO" '你叫什么' s13-a-name "$A_TOKEN")"; contains "$a_name" 小满 'A name'; absent "$a_name" 阿福 'A name isolation'
b_name="$(reply "$B_NO" '你是什么动物' s13-b-species "$B_TOKEN")"; contains "$b_name" 狗 'B species'; absent "$b_name" 猫 'B species isolation'
camera="$(reply "$A_NO" '你能看见我吗' s13-camera "$A_TOKEN")"; contains "$camera" 不能 'capability boundary'; absent "$camera" 一直看着 'capability boundary'

a_save="$(reply "$A_NO" '记住，我不喜欢下雨' s13-a-save "$A_TOKEN")"; contains "$a_save" 记住 'explicit save'
b_save="$(reply "$B_NO" '记住，我喜欢热咖啡' s13-b-save "$B_TOKEN")"; contains "$b_save" 记住 'B explicit save'
a_rain="$(reply "$A_NO" '今天又下雨了' s13-a-rain "$A_TOKEN")"; contains "$a_rain" 不喜欢 'relevant memory'
a_list="$(reply "$A_NO" '你记得我什么' s13-a-list "$A_TOKEN")"; contains "$a_list" 下雨 'A memory list'; absent "$a_list" 热咖啡 'A no B memory'
b_list="$(reply "$B_NO" '你记得我什么' s13-b-list "$B_TOKEN")"; contains "$b_list" 热咖啡 'B memory list'; absent "$b_list" 下雨 'B no A memory'

forgot="$(reply "$A_NO" '忘掉我不喜欢下雨这件事' s13-a-forget "$A_TOKEN")"; contains "$forgot" 不会再 'forget confirmation'
after="$(reply "$A_NO" '你记得我不喜欢下雨吗' s13-a-after "$A_TOKEN")"; contains "$after" 没有记住 'forgotten recall'

AUTH_TOKEN="$A_TOKEN" curl -fsS "$BASE_URL/pets/$A_NO/state" >/dev/null
outing="$(reply "$A_NO" '可以去，但别走太远' s13-a-advice "$A_TOKEN")"; contains "$outing" OUTING 'outing start'
state="$(reply "$A_NO" '你在哪' s13-a-state "$A_TOKEN")"; contains "$state" 树林 'outing state'; absent "$state" 湖边小屋 'outing state truth'

for i in $(seq 1 20); do
  reply "$A_NO" '你叫什么' "s13-a-loop-$i" "$A_TOKEN" >/tmp/s13-a-$i &
  pid_a=$!
  reply "$B_NO" '你叫什么' "s13-b-loop-$i" "$B_TOKEN" >/tmp/s13-b-$i &
  pid_b=$!
  wait "$pid_a"
  wait "$pid_b"
done
for i in $(seq 1 20); do contains "$(cat /tmp/s13-a-$i)" 小满 'A concurrent isolation'; absent "$(cat /tmp/s13-a-$i)" 阿福 'A concurrent isolation'; contains "$(cat /tmp/s13-b-$i)" 阿福 'B concurrent isolation'; absent "$(cat /tmp/s13-b-$i)" 小满 'B concurrent isolation'; done

printf 'PASS P0-M4D chat truth and memory smoke\n'
