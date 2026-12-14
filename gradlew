#!/bin/sh
# gradle-wrapper.jar gerektirmeyen basit gradlew.
# Gradle 8.10.2'yi (Fabric Loom 1.7 ile uyumlu) bir kez indirir, sonra onu çalıştırır.
GRADLE_VERSION=8.10.2
DIR="$(cd "$(dirname "$0")" && pwd)"
BOOT="$DIR/.gradle-bootstrap"
GRADLE_HOME="$BOOT/gradle-$GRADLE_VERSION"

if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  mkdir -p "$BOOT"
  URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  ZIP="$BOOT/gradle.zip"
  echo "Gradle $GRADLE_VERSION indiriliyor..."
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$ZIP" "$URL" || exit 1
  elif command -v wget >/dev/null 2>&1; then
    wget -q -O "$ZIP" "$URL" || exit 1
  else
    echo "curl veya wget gerekli" >&2
    exit 1
  fi
  unzip -q -o "$ZIP" -d "$BOOT" || exit 1
  rm -f "$ZIP"
  chmod +x "$GRADLE_HOME/bin/gradle"
fi

exec "$GRADLE_HOME/bin/gradle" "$@"
