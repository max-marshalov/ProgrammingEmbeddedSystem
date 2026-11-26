#!/bin/sh
# QEMU smoke test: load the asset image into flash, read the tables, draw a
# frame into CCM, and check the result word.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../../.." && pwd)
COMPILER=${COMPILER:-${LUCH:-$root/compiler/dist/linux/luch/bin/luch}}
qemu="${LUCH_QEMU:-/usr/bin/qemu-system-arm}"
llvm="${LUCH_LLVM_BIN:-/usr/bin}"
src="$root/examples/doom/src/main.luch"
assets="$root/examples/doom/assets/doom_assets.bin"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
"$COMPILER" "$src" --profile qemu --feature probe --feature probe_assets \
    --llvm-bin "$llvm" -o "$tmp/probe.bin"
python3 "$root/compiler/runtime/tests/qemu_probe.py" \
    --qemu "$qemu" --bin "$tmp/probe.bin" --elf "$tmp/probe.elf" --state 2 \
    --load "0x08040000:$assets" \
    --expect 0x10008400:0x600d \
    --dump "0x10008000:1024:$tmp/frame.bin"
python3 - "$tmp/frame.bin" <<'PY'
import sys
from pathlib import Path
frame = Path(sys.argv[1]).read_bytes()
assert len(frame) == 1024, len(frame)
assert sum(byte.bit_count() for byte in frame) > 100, "frame is empty"
print(f"frame bytes={len(frame)} set_pixels={sum(byte.bit_count() for byte in frame)}")
PY
