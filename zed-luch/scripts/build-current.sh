#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SOURCE="${1:?usage: build-current.sh <file.luch> [output.ll]}"
OUTPUT="${2:-$ROOT/.zed/build/$(basename "${SOURCE%.luch}").ll}"
JAR="${LUCH_JAR:-$ROOT/compiler/target/compiler-0.1.0-SNAPSHOT.jar}"

if [[ "$SOURCE" != /* ]]; then
  SOURCE="$ROOT/$SOURCE"
fi
if [[ "$OUTPUT" != /* ]]; then
  OUTPUT="$ROOT/$OUTPUT"
fi
if [[ ! -f "$JAR" ]]; then
  echo "Missing compiler JAR: $JAR" >&2
  echo "Build it first: cd compiler && sh mvnw -Dkotlin.compiler.daemon=false package" >&2
  exit 1
fi

mkdir -p "$(dirname "$OUTPUT")"
exec java -jar "$JAR" "$SOURCE" -o "$OUTPUT"
