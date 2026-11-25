#!/bin/sh
# M2 acceptance: the same engine code must produce the same 128x64 frame in
# QEMU (assets loaded into flash) and on the host (assets mmap'ed).
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../../.." && pwd)
COMPILER=${COMPILER:-${LUCH:-$root/compiler/dist/linux/luch/bin/luch}}
qemu="${LUCH_QEMU:-/usr/bin/qemu-system-arm}"
llvm="${LUCH_LLVM_BIN:-/usr/bin}"
assets="$root/examples/doom/assets/doom_assets.bin"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

"$COMPILER" "$root/examples/doom/src/main.luch" --profile qemu --feature probe --feature probe_map --llvm-bin "$llvm" -o "$tmp/qemu.bin"
python3 "$root/compiler/runtime/tests/qemu_probe.py" \
    --qemu "$qemu" --bin "$tmp/qemu.bin" --elf "$tmp/qemu.elf" --state 2 \
    --load "0x08040000:$assets" \
    --expect 0x10008400:0x600d \
    --dump "0x10008000:1024:$tmp/qemu.frame"

"$COMPILER" "$root/examples/doom/src/host.luch" -o "$tmp/host.ll"
clang -O2 -Wno-override-module "$tmp/host.ll" "$root/examples/doom/host/harness.c" -o "$tmp/host"
"$tmp/host" "$assets" "$tmp/host.frame" >/dev/null
cmp "$tmp/qemu.frame" "$tmp/host.frame"
python3 - "$tmp/qemu.frame" <<'PY'
import sys
from pathlib import Path
frame = Path(sys.argv[1]).read_bytes()
assert len(frame) == 1024, len(frame)
assert sum(byte.bit_count() for byte in frame) > 100, "frame is empty"
print(f"QEMU/host frames identical, set_pixels={sum(byte.bit_count() for byte in frame)}")
PY
