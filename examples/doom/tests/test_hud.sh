#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-hud-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_hud --llvm-bin "$LLVM_BIN" -o "$OUT/hud.bin"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" \
    --qemu "$QEMU" \
    --bin "$OUT/hud.bin" \
    --elf "$OUT/hud.elf" \
    --state 2 \
    --load "0x08040000:$ROOT/assets/doom_assets.bin" \
    --dump "0x10008000:1024:$OUT/frame.bin"

python3 - "$OUT/frame.bin" <<'PY'
import sys
from pathlib import Path
data = Path(sys.argv[1]).read_bytes()
if len(data) != 1024:
    raise SystemExit(f"frame is {len(data)} bytes, expected 1024")

def lit(x0, x1, y0=58, y1=62):
    return any((data[(y // 8) * 128 + x] >> (y % 8)) & 1
               for y in range(y0, y1 + 1)
               for x in range(x0, x1 + 1))

for name, x0, x1 in (("H", 2, 4), ("A", 22, 24), ("B", 42, 44)):
    if not lit(x0, x1):
        raise SystemExit(f"missing HUD label {name}")
for x0, x1 in ((17, 21), (37, 41), (57, 59)):
    if lit(x0, x1, 56, 63):
        raise SystemExit(f"HUD gap {x0}-{x1} is not empty")
# Open-bowl B: right column is off on rows 0/2/4 and on on rows 1/3.
for row in (0, 2, 4):
    if lit(44, 44, 58 + row, 58 + row):
        raise SystemExit(f"B is closed like an 8 at row {row}")
for row in (1, 3):
    if not lit(44, 44, 58 + row, 58 + row):
        raise SystemExit(f"B lost its right bar at row {row}")
print("ok: H/A/B labels, open B, and gaps")
PY
