#!/bin/sh
# Door special 1 opens from the front side and stays open for the probe window.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-doors-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_door --llvm-bin /usr/bin -o "$OUT/door.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" --bin "$OUT/door.bin" \
  --elf "$OUT/door.elf" --state 2 --load "0x08040000:$ASSET" --expect 0x10008460:1
