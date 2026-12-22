#!/usr/bin/env bash
# Builds Meowgard from this source. Needs Java 25 (java -version). Jars end up in ./out with their SHA-256.
set -e
cd "$(dirname "$0")"
mkdir -p out
for v in 26.2 26.3; do
  (cd "$v" && chmod +x gradlew && ./gradlew build --no-daemon)
  cp $(ls "$v"/build/libs/*.jar | grep -v -- -sources) out/
done
cd out && sha256sum *.jar
