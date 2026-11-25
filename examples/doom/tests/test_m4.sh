#!/bin/sh
# M4/M5 gameplay smoke: movement, combat/pickup, door use.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-play-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

run() {
    name=$1
    src=$2
    "$COMPILER" "$src" --profile qemu --llvm-bin "$LLVM_BIN" -o "$OUT/$name.bin"
}

run player "$ROOT/src/probe_player/main.luch"
python3 -c "import struct;open('$OUT/tape.bin','wb').write(struct.pack('<IIiI',0,20,8,0))"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" \
    --bin "$OUT/player.bin" --elf "$OUT/player.elf" --state 2 \
    --load "0x08040000:$ASSET" --load "0x10000000:$OUT/tape.bin" \
    --dump "0x10008440:20:$OUT/player.out"
python3 - "$OUT/player.out" <<'PY'
import struct, sys
v = struct.unpack("<5I", open(sys.argv[1], "rb").read())
y = v[1] - 2**32 if v[1] > 2**31 else v[1]
assert v[0] >> 16 == 1056 and y >> 16 == -3456, (v[0] / 65536, y / 65536)
assert v[4] == 20, v[4]
print("movement ok")
PY

run actors "$ROOT/src/probe_actors/main.luch"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" \
    --bin "$OUT/actors.bin" --elf "$OUT/actors.elf" --state 2 \
    --load "0x08040000:$ASSET" --dump "0x10008460:8:$OUT/actors.out"
python3 - "$OUT/actors.out" <<'PY'
import struct, sys
ammo, weapon = struct.unpack("<2I", open(sys.argv[1], "rb").read())
assert ammo == 68 and weapon == 2, (ammo, weapon)
print("combat/pickup ok")
PY

run door "$ROOT/src/probe_door/main.luch"
python3 "$ROOT/../../compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" \
    --bin "$OUT/door.bin" --elf "$OUT/door.elf" --state 2 \
    --load "0x08040000:$ASSET" --dump "0x10008460:4:$OUT/door.out"
python3 - "$OUT/door.out" <<'PY'
import struct, sys
changed, = struct.unpack("<I", open(sys.argv[1], "rb").read())
assert changed == 1, changed
print("door ok")
PY
