#!/bin/sh
# M6: deterministic start-to-exit route through E1M1 and E1M2.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-walk-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_walk --llvm-bin "$LLVM_BIN" -o "$OUT/walk.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" --timeout 240 \
    --bin "$OUT/walk.bin" --elf "$OUT/walk.elf" --state 2 \
    --load "0x08040000:$ASSET" --dump "0x10008460:8:$OUT/walk.out" \
    --dump "0x10008470:16:$OUT/walk.end"
python3 - "$OUT/walk.out" "$OUT/walk.end" <<'PY'
import struct, sys
completed, ticks = struct.unpack("<2I", open(sys.argv[1], "rb").read())
end_x, end_y, route_index, done = struct.unpack("<4I", open(sys.argv[2], "rb").read())
assert completed == 2, completed
assert ticks == 3336, ticks
assert (end_x, end_y) == (0xFEC8E800, 153188352), (end_x, end_y)
assert (route_index, done) == (436, 1), (route_index, done)
sx = end_x - (1 << 32) if end_x & 0x80000000 else end_x
tx = -((-sx) // 65536) if sx < 0 else sx // 65536
print(f"walkthrough ok: 2 levels, {ticks} ticks, end ({tx}, {end_y >> 16})")
PY
