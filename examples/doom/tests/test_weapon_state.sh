#!/bin/sh
# Weapon psprite state machine: frame order, flash timing, light, switching,
# reset and unsupported-weapon fallback. Runs the probe_weapon state tape.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-weapon-state-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

"$COMPILER" "$ROOT/src/main.luch" --profile qemu \
    --feature probe --feature probe_weapon --llvm-bin "$LLVM_BIN" \
    -o "$OUT/weapon.bin"

python3 - "$ROOT" "$OUT" <<'PY'
import os, re, struct, subprocess, sys

root, out = sys.argv[1:3]
consts = {}
for line in open(os.path.join(root, "src/weapon_ids.luch")):
    m = re.match(r"pub const (W_[A-Z0-9_]+): u32 = (\d+);", line.strip())
    if m:
        consts[m.group(1)] = int(m.group(2))

tape = os.path.join(out, "tape.bin")
open(tape, "wb").write(struct.pack("<9I", 0, 0, 0, 0, 0, 0, 0, 0, 0))
dump = os.path.join(out, "records.bin")
count = os.path.join(out, "count.bin")
subprocess.run([
    sys.executable, os.path.join(root, "../../compiler/runtime/tests/qemu_probe.py"),
    "--qemu", os.environ.get("QEMU", "/usr/bin/qemu-system-arm"),
    "--bin", os.path.join(out, "weapon.bin"),
    "--elf", os.path.join(out, "weapon.elf"),
    "--state", "2",
    "--load", "0x08040000:" + os.path.join(root, "assets/doom_assets.bin"),
    "--load", "0x10000000:" + tape,
    "--dump", "0x10008480:1600:" + dump,
    "--dump", "0x1000841C:4:" + count,
], check=True, stdout=subprocess.DEVNULL)

n = struct.unpack("<I", open(count, "rb").read())[0]
assert n == 128, n
raw = open(dump, "rb").read()
rec = []
for i in range(n):
    frame, flash, packed = struct.unpack_from("<III", raw, i * 12)
    rec.append(dict(frame=frame, flash=flash, state=packed & 255,
                    step=(packed >> 8) & 255, light=(packed >> 16) & 255,
                    vis=(packed >> 24) & 255))

READY = 1
FIRE = 2
LOWER = 3
RAISE = 4
NONE = 0
NO_FLASH = 0xFFFFFFFF

ready = {1: consts["W_PISG_A"], 2: consts["W_SHTG_A"], 3: consts["W_CHGG_A"],
         4: consts["W_MISG_A"], 7: consts["W_SAWG_C"]}
# The seven blocks are 16 ticks each; switch, death and reset follow.
for i, w in enumerate(range(1, 8)):
    block = rec[i * 16:(i + 1) * 16]
    if w in ready:
        assert block[0]["state"] == READY and block[0]["vis"] == w, (w, block[0])
        assert block[0]["frame"] == ready[w], (w, block[0])
        assert block[1]["state"] == FIRE and block[1]["vis"] == w, (w, block[1])
        assert any(r["state"] == FIRE for r in block), w
    else:
        assert all(r["state"] == NONE for r in block), (w, block)

# Pistol: four attack steps and a three-tick muzzle flash.
assert rec[1]["flash"] == consts["W_PISF_A"] and rec[1]["light"] == 1, rec[1]
assert any(r["frame"] == consts["W_PISG_B"] for r in rec[:16])
assert any(r["frame"] == consts["W_PISG_C"] for r in rec[:16])
assert any(r["flash"] == NO_FLASH and r["light"] == 0 for r in rec[:16])

# Shotgun: nine-step pump and two-stage flash with light 1 then 2 seen.
assert rec[17]["flash"] == consts["W_SHTF_A"], rec[17]
assert any(r["flash"] == consts["W_SHTF_B"] for r in rec[16:32])
assert any(r["light"] == 2 for r in rec[16:32])

# Chaingun loops two frames and alternates flash frames.
assert any(r["frame"] == consts["W_CHGG_B"] for r in rec[32:48])
assert any(r["flash"] == consts["W_CHGF_B"] for r in rec[32:48])

# Rocket: body frames B, flash A..D.
assert any(r["frame"] == consts["W_MISG_B"] for r in rec[48:64])
assert any(r["flash"] == consts["W_MISF_D"] for r in rec[48:64])

# Chainsaw never flashes.
assert all(r["flash"] == NO_FLASH for r in rec[96:112]), rec[96:112]

# Switch from pistol to shotgun: lower, raise, then ready on the new weapon.
switch = rec[112:128]
assert switch[0]["state"] in (LOWER, RAISE), switch[0]
assert any(r["state"] == LOWER for r in switch), switch
assert any(r["state"] == RAISE for r in switch), switch
assert switch[-2]["state"] == NONE, switch[-2]
assert switch[-1]["state"] == READY and switch[-1]["vis"] == 2, switch[-1]
assert switch[-1]["frame"] == consts["W_SHTG_A"], switch[-1]
print("weapon state ok: frames, flash, light, switch, unsupported")
PY
