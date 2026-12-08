#!/bin/sh
# Exercise lift 62, floor 36, sector damage, GR 46, scroll 48 and donut 9.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-specials-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_accept --llvm-bin /usr/bin -o "$OUT/specials.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" --bin "$OUT/specials.bin" \
  --elf "$OUT/specials.elf" --state 2 --load "0x08040000:$ASSET" --expect 0x10008460:0
