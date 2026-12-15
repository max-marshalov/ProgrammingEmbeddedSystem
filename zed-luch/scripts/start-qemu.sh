#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ELF="$ROOT/.zed/build/firmware.elf"
PORT="${1:-3334}"
LLVM_BIN="${LUCH_LLVM_BIN:-$ROOT/.tools/llvm-23.1/bin}"

if [[ ! -x "$LLVM_BIN/llvm-objcopy" ]]; then
  LLVM_BIN="${LUCH_LLVM_BIN:-/usr/lib/llvm-23/bin}"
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
exec python3 "${ARGS[@]}"
