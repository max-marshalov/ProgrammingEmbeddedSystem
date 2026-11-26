#!/bin/sh
# E1M1 exit switch must request a level transition from the front side.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-exit-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_exit --llvm-bin /usr/bin -o "$OUT/exit.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" --bin "$OUT/exit.bin" \
  --elf "$OUT/exit.elf" --state 2 --load "0x08040000:$ASSET" --expect 0x10008460:1
