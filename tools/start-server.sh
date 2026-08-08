#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
export DB_URL="${DB_URL:-jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai}"
export DB_USERNAME="${DB_USERNAME:-root}"
export DB_PASSWORD="${DB_PASSWORD:-}"
export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:-local}"
export VIRTUAL_PET_AI_MODE="${VIRTUAL_PET_AI_MODE:-provider}"
export VIRTUAL_PET_AI_BASE_URL="${VIRTUAL_PET_AI_BASE_URL:-https://api.deepseek.com}"
export VIRTUAL_PET_AI_API_KEY="${VIRTUAL_PET_AI_API_KEY:-sk-6456191c34b54ae4808ecffc4c048e98}"
export VIRTUAL_PET_AI_MODEL="${VIRTUAL_PET_AI_MODEL:-deepseek-v4-flash}"
# The account/password facade is intentionally limited to the local profile.
export VIRTUAL_PET_MOCK_PASSWORD_AUTH_ENABLED="${VIRTUAL_PET_MOCK_PASSWORD_AUTH_ENABLED:-true}"

if [[ "${VIRTUAL_PET_MOCK_PASSWORD_AUTH_ENABLED}" == "true" && "${SPRING_PROFILES_ACTIVE}" != *"local"* && "${SPRING_PROFILES_ACTIVE}" != *"dev"* && "${SPRING_PROFILES_ACTIVE}" != *"test"* ]]; then
  echo "Mock password login requires a local, dev, or test Spring profile." >&2
  exit 1
fi

AUTH_SECRET="${VIRTUAL_PET_AUTH_SECRET:-}"
if [[ -z "${AUTH_SECRET}" ]]; then
  AUTH_SECRET="$(openssl rand -hex 32)"
  export VIRTUAL_PET_AUTH_SECRET="${AUTH_SECRET}"
  echo "Generated a temporary local VIRTUAL_PET_AUTH_SECRET for this server process. Existing login tokens will reset after restart."
elif [[ ${#AUTH_SECRET} -lt 32 ]]; then
  echo "VIRTUAL_PET_AUTH_SECRET must contain at least 32 characters; current length: ${#AUTH_SECRET}." >&2
  exit 1
fi

cd "$ROOT_DIR/server-java"
exec mvn spring-boot:run
