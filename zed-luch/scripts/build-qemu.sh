#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
BUILD="$ROOT/.zed/build"
JAR="${LUCH_JAR:-$ROOT/compiler/target/compiler-0.1.0-SNAPSHOT.jar}"
LLVM_BIN="${LUCH_LLVM_BIN:-$ROOT/.tools/llvm-23.1/bin}"

if [[ ! -x "$LLVM_BIN/clang" && -z "${LUCH_LLVM_BIN:-}" ]]; then
  if [[ -x "/usr/lib/llvm-23/bin/clang" ]]; then
    LLVM_BIN="/usr/lib/llvm-23/bin"
  elif command -v clang >/dev/null 2>&1; then
    LLVM_BIN="$(cd "$(dirname "$(command -v clang)")" && pwd)"
  fi
fi
if [[ ! -f "$JAR" ]]; then
  echo "Missing compiler JAR: $JAR" >&2
  echo "Build it first: cd compiler && sh mvnw -Dkotlin.compiler.daemon=false package" >&2
  exit 1
fi
if [[ ! -x "$LLVM_BIN/clang" ]]; then
  echo "LLVM 23.1 not found in $LLVM_BIN; set LUCH_LLVM_BIN" >&2
  exit 1
fi

mkdir -p "$BUILD"
exec java -jar "$JAR" \
  "$ROOT/compiler/src/test/resources/debugger/main.luch" \
  --profile qemu -g \
  --runtime "$ROOT/compiler/runtime" \
  --llvm-bin "$LLVM_BIN" \
  -o "$BUILD/firmware.bin"
