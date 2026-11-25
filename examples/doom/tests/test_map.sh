#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-map-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_blockmap --llvm-bin "$LLVM_BIN" -o "$OUT/map.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" \
    --bin "$OUT/map.bin" --elf "$OUT/map.elf" --state 2 \
    --load "0x08040000:$ROOT/assets/doom_assets.bin"
