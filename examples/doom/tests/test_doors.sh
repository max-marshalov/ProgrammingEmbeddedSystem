#!/bin/sh
# Door special 1 opens from the front side and stays open for the probe window.
# The rendered frame is pinned: flats must follow the live ceiling, not the
# static sector record loaded from the asset.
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
  --elf "$OUT/door.elf" --state 2 --load "0x08040000:$ASSET" --expect 0x10008460:1 \
  --dump "0x10008000:1024:$OUT/frame.bin"
echo "e39cda9ff5ae6e55765035bdb6cb654a37da3d14984686f382a77e188c46dda9  $OUT/frame.bin" | sha256sum -c -
