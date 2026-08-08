#!/bin/sh
set -eu

# Xcode does not receive `flutter run --dart-define` arguments. Refresh the
# generated Flutter build settings before a manual Xcode Debug launch so it
# cannot accidentally reuse a previous terminal run's API endpoint.
PROJECT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
GENERATED="$PROJECT_DIR/ios/Flutter/Generated.xcconfig"
FLUTTER_ROOT="$(sed -n 's|^FLUTTER_ROOT=||p' "$GENERATED" | head -n 1 || true)"

if [ -n "$FLUTTER_ROOT" ] && [ -x "$FLUTTER_ROOT/bin/flutter" ]; then
  FLUTTER_BIN="$FLUTTER_ROOT/bin/flutter"
elif command -v flutter >/dev/null 2>&1; then
  FLUTTER_BIN="$(command -v flutter)"
else
  echo "Flutter SDK was not found; cannot prepare Xcode Dart defines." >&2
  exit 1
fi

cd "$PROJECT_DIR"
"$FLUTTER_BIN" build ios --config-only --debug --simulator \
  --dart-define=APP_ENV=local \
  --dart-define=API_BASE_URL=http://127.0.0.1:8080/api
