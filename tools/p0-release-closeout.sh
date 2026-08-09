#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RELEASE_API_BASE_URL="${P0_RELEASE_API_BASE_URL:-}"

if [[ -z "$RELEASE_API_BASE_URL" ]]; then
  echo "P0_RELEASE_API_BASE_URL is required and must be the production HTTPS API base URL." >&2
  exit 1
fi
if [[ "$RELEASE_API_BASE_URL" != https://* ]]; then
  echo "P0_RELEASE_API_BASE_URL must use HTTPS." >&2
  exit 1
fi
if [[ "$RELEASE_API_BASE_URL" =~ (localhost|127\.0\.0\.1|\[::1\]|10\.0\.2\.2) ]]; then
  echo "P0_RELEASE_API_BASE_URL cannot use a loopback or emulator host." >&2
  exit 1
fi

cd "$PROJECT_ROOT"

secret_files="$(rg -l --hidden \
  --glob '!.git/**' \
  --glob '!**/build/**' \
  --glob '!**/target/**' \
  --glob '!client-unity/Assets/ThirdParty/**' \
  '(sk-[A-Za-z0-9_-]{20,}|-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{20,})' \
  . || true)"
if [[ -n "$secret_files" ]]; then
  echo "Potential committed credentials found:" >&2
  printf '%s\n' "$secret_files" >&2
  exit 1
fi

bash -n tools/start-server.sh

(
  cd server-java
  mvn -q test
  mvn -q -DskipTests package
)

(
  cd flutter-client
  flutter pub get
  dart format --output=none --set-exit-if-changed lib test integration_test
  flutter analyze
  flutter test --reporter compact
  if [[ "$(uname -s)" == "Darwin" ]]; then
    flutter test integration_test/app_flow_test.dart -d macos
    flutter build macos --release \
      --dart-define=APP_ENV=production \
      --dart-define="API_BASE_URL=$RELEASE_API_BASE_URL"
    flutter build ios --release --no-codesign \
      --dart-define=APP_ENV=production \
      --dart-define="API_BASE_URL=$RELEASE_API_BASE_URL"
  fi
  ALLOW_UNSIGNED_RELEASE=true flutter build appbundle --release \
    --dart-define=APP_ENV=production \
    --dart-define="API_BASE_URL=$RELEASE_API_BASE_URL"
)

echo "PASS P0_RELEASE_CLOSEOUT automated gate"
