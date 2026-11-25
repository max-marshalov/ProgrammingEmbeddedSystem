#!/bin/sh
# M6: deterministic autopilot completes E1M1 -> E1M2 exit.
# The autopilot uses RADIUS=1 to keep the tape within 1400 ticks; the game
# platform keeps RADIUS=16.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-walk-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_walk --llvm-bin "$LLVM_BIN" -o "$OUT/walk.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" --timeout 30 \
    --bin "$OUT/walk.bin" --elf "$OUT/walk.elf" --state 2 \
    --load "0x08040000:$ROOT/assets/doom_assets.bin" \
    --dump "0x10008460:32:$OUT/walk.out"
python3 - "$OUT/walk.out" <<'PY'
import struct, sys
v = struct.unpack("<8i", open(sys.argv[1], "rb").read())
assert v[0] == 2, v
assert 0 < v[1] <= 1400, v
x, y = v[4] / 65536, v[5] / 65536
assert v[6] == 188 and v[7] == 1, v
assert abs(x - (-256)) < 80 and abs(y - 2250) < 80, (x, y)
print(f"walkthrough ok: 2 levels, {v[1]} ticks, end ({x:.0f},{y:.0f})")
PY
