#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ELF="$ROOT/.zed/build/firmware.elf"
PORT="${1:-3334}"
LLVM_BIN="${LUCH_LLVM_BIN:-$ROOT/.tools/llvm-23.1/bin}"

if [[ ! -x "$LLVM_BIN/llvm-objcopy" && -z "${LUCH_LLVM_BIN:-}" ]]; then
  if [[ -x "/usr/lib/llvm-23/bin/llvm-objcopy" ]]; then
    LLVM_BIN="/usr/lib/llvm-23/bin"
  elif command -v llvm-objcopy >/dev/null 2>&1; then
    LLVM_BIN="$(cd "$(dirname "$(command -v llvm-objcopy)")" && pwd)"
  fi
fi
if [[ ! -f "$ELF" ]]; then
  echo "Missing $ELF; run the QEMU build task first" >&2
  exit 1
fi

ARGS=(
  "$ROOT/compiler/tools/luch_debug.py" "$ELF"
  --llvm-bin "$LLVM_BIN"
  --serve "$PORT"
)
if [[ -n "${LUCH_QEMU:-}" ]]; then
  ARGS+=(--qemu "$LUCH_QEMU")
fi
echo "Debug ELF: $ELF"
exec python3 "${ARGS[@]}"
