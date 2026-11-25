#!/bin/sh
# M7: flash image + assets fit the 2 MiB part; RAM data+bss fit 192 KiB.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
LLVM_SIZE=${LLVM_SIZE:-llvm-size}
OUT=${TMPDIR:-/tmp}/doom-size-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile flash --llvm-bin "$LLVM_BIN" -o "$OUT/doom.bin"
python3 - "$OUT/doom.bin" "$ROOT/assets/doom_assets.bin" "$OUT/doom.elf" <<'PY'
import os, subprocess, sys
fw, assets, elf = sys.argv[1:4]
fs, a = os.path.getsize(fw), os.path.getsize(assets)
assert fs <= 0x00040000, (fs, "firmware overlaps asset region")
assert 0x08040000 + a <= 0x08200000, (a, "assets exceed flash")
out = subprocess.check_output([os.environ.get("LLVM_SIZE", "llvm-size"), "-A", elf], text=True)
sec = {}
for line in out.splitlines():
    p = line.split()
    if len(p) >= 2 and p[0] in (".text", ".data", ".bss"):
        sec[p[0]] = int(p[1])
ram = sec.get(".data", 0) + sec.get(".bss", 0)
assert ram < 192 * 1024, sec
print(f"size ok: firmware={fs} assets={a} data+bss={ram}")
PY
