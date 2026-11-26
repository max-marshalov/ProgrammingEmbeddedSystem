#!/bin/sh
# M0: compile the compiler probe for QEMU, preload its flash word, and check
# that every language/runtime assert in probes/probe_m0.luch passes.
set -eu

ROOT=$(CDPATH= cd -- "$(dirname "$0")/../../.." && pwd)
LUCH=${LUCH:-"$ROOT/compiler/dist/linux/luch/bin/luch"}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT HUP INT TERM

"$LUCH" "$ROOT/examples/doom/src/main.luch" \
    --profile qemu --feature probe --feature probe_m0 \
    --llvm-bin "$LLVM_BIN" -o "$TMP/probe.bin"
printf '\x78\x56\x34\x12' > "$TMP/flash-word.bin"
python3 "$ROOT/compiler/runtime/tests/qemu_probe.py" \
    --qemu "$QEMU" --bin "$TMP/probe.bin" --elf "$TMP/probe.elf" \
    --state 2 --load "0x08040000:$TMP/flash-word.bin"
