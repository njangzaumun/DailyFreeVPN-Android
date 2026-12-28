#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
src=src/com/dailyfreevpn/shop
checks=(Links Profile TelegramLink LinkMonitor)
files=()
for name in "${checks[@]}"; do files+=("$src/$name.java" "tests/${name}Test.java"); done
javac --release 8 -encoding UTF-8 -d "$out" "${files[@]}"
for name in "${checks[@]}"; do java -cp "$out" "com.dailyfreevpn.shop.${name}Test"; done
case "${1:-}" in
    '') ;;
    --android)
        : "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
        platform="$ANDROID_HOME/platforms/android-36/android.jar"
        javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_HOME/build-tools/35.0.0/core-lambda-stubs.jar:$platform" \
            -d "$out" tests/AndroidCompileOnly.java "$src"/*.java
        echo 'Android compile check passed'
        ;;
    *) echo 'Usage: bash check.sh [--android]' >&2; exit 2 ;;
esac
