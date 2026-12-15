#!/bin/sh
# Weapon overlay: geometry, clipping above the HUD, flash placement and
# determinism. Uses probe_weapon overlay mode, where the world is not drawn.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${QEMU:-/usr/bin/qemu-system-arm}
OUT=${TMPDIR:-/tmp}/doom-weapon-render-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

"$COMPILER" "$ROOT/src/main.luch" --profile qemu \
    --feature probe --feature probe_weapon --llvm-bin "$LLVM_BIN" \
    -o "$OUT/weapon.bin"

python3 - "$ROOT" "$OUT" <<'PY'
import os, struct, subprocess, sys

root, out = sys.argv[1:3]
CASES = [
    ("pistol ready", 1, -1, 0),
    ("pistol fire", 1, 0, 0),
    ("pistol flash", 1, -1, 1),
    ("shotgun ready", 2, -1, 0),
    ("shotgun reload", 2, 4, 0),
    ("chaingun", 3, -1, 0),
    ("rocket", 4, -1, 0),
    ("saw", 7, -1, 0),
]

def pixels(data):
    return {(x, y) for y in range(64) for x in range(128)
            if (data[(y // 8) * 128 + x] >> (y % 8)) & 1}

def run(name, wid, step, flash, repeat=1):
    tape = os.path.join(out, name.replace(" ", "_") + ".tape")
    frame = os.path.join(out, name.replace(" ", "_") + ".bin")
    open(tape, "wb").write(struct.pack("<9I", 2, wid, step & 0xFFFFFFFF,
                                       flash, repeat, 0, 0, 0, 0))
    subprocess.run([
        sys.executable, os.path.join(root, "../../compiler/runtime/tests/qemu_probe.py"),
        "--qemu", os.environ.get("QEMU", "/usr/bin/qemu-system-arm"),
        "--bin", os.path.join(out, "weapon.bin"),
        "--elf", os.path.join(out, "weapon.elf"),
        "--state", "2",
        "--load", "0x08040000:" + os.path.join(root, "assets/doom_assets.bin"),
        "--load", "0x10000000:" + tape,
        "--dump", "0x10008000:1024:" + frame,
    ], check=True, stdout=subprocess.DEVNULL)
    return open(frame, "rb").read()

frames = {}
for name, wid, step, flash in CASES:
    data = run(name, wid, step, flash)
    pts = pixels(data)
    assert pts, name
    assert max(y for _, y in pts) < 56, (name, "weapon below HUD")
    assert len(data) == 1024
    frames[name] = (data, pts)

# The pistol sits in the centre of the view and above the HUD.
body = frames["pistol ready"][1]
xs = [x for x, _ in body]
ys = [y for _, y in body]
assert 40 <= min(xs) <= 60 and 50 <= max(xs) <= 80, (min(xs), max(xs))
assert 35 <= min(ys) <= 50 and 50 <= max(ys) <= 55, (min(ys), max(ys))

# The flash sits above the barrel and adds more white than the body alone.
flash = frames["pistol flash"][1]
assert min(y for _, y in flash) < min(ys) - 2, "flash is not above the barrel"
assert len(flash) > len(body), (len(flash), len(body))

# The reload art is tall but must still be clipped at the HUD.
reload = frames["shotgun reload"][1]
assert min(y for _, y in reload) >= 0
assert max(y for _, y in reload) < 56
assert len(reload) > 150, len(reload)

# Every supported weapon draws a non-trivial white silhouette above the HUD.
names = [n for n, wid, step, flash in CASES if not n.endswith("flash")]
for name in names:
    assert len(frames[name][1]) >= 20, (name, len(frames[name][1]))

# Rendering is deterministic.
again = run("pistol ready", 1, -1, 0)
assert again == frames["pistol ready"][0], "weapon overlay is not deterministic"
print("weapon render ok: geometry, clip, flash, determinism")
PY
