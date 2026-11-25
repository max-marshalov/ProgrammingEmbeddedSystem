#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-render-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_render --llvm-bin "$LLVM_BIN" -o "$OUT/render.bin"
python3 "$ROOT/tests/test_render.py" \
    --probe "$ROOT/../../compiler/runtime/tests/qemu_probe.py" \
    --qemu "$QEMU" \
    --bin "$OUT/render.bin" \
    --elf "$OUT/render.elf" \
    --asset "$ROOT/assets/doom_assets.bin"
