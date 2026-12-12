#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ ! -f gradlew || ! -f gradle/wrapper/gradle-wrapper.jar ]]; then
  tmp=$(mktemp -d)
  trap 'rm -rf "$tmp"' EXIT
  curl -fL 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.0/forge-1.20.1-47.4.0-mdk.zip' -o "$tmp/mdk.zip"
  unzip -q "$tmp/mdk.zip" -d "$tmp/mdk"
  cp "$tmp/mdk/gradlew" "$tmp/mdk/gradlew.bat" .
  mkdir -p gradle/wrapper
  cp "$tmp/mdk/gradle/wrapper/"* gradle/wrapper/
fi
bash gradlew build
