#!/bin/sh
# Same camera rendered once and twice must produce identical frames.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
ASSET=$ROOT/assets/doom_assets.bin
OUT=${TMPDIR:-/tmp}/doom-det-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe --feature probe_render --llvm-bin /usr/bin -o "$OUT/r.bin"
python3 - "$ROOT" "$QEMU" "$ASSET" "$OUT" <<'PY'
import struct, subprocess, sys
from pathlib import Path
root, qemu, asset, out = map(Path, sys.argv[1:])
for repeat, name in ((1, "one"), (2, "two")):
    tape = out / f"t{repeat}.bin"
    tape.write_bytes(struct.pack("<iiIIIIiii", 1056, -3616, 1024, 0, repeat,
                                 0, 0, 0, 0))
    subprocess.run([sys.executable, str(root / "../../compiler/runtime/tests/qemu_probe.py"),
                    "--qemu", str(qemu), "--bin", str(out / "r.bin"),
                    "--elf", str(out / "r.elf"), "--state", "2",
                    "--load", f"0x08040000:{asset}",
                    "--load", f"0x10000000:{tape}",
                    "--dump", f"0x10008000:1024:{out / (name + '.frame')}"],
                   check=True, stdout=subprocess.DEVNULL)
a = (out / "one.frame").read_bytes()
b = (out / "two.frame").read_bytes()
assert sum(bin(b).count("1") for b in a) > 819, "first frame is mostly blank"
assert a == b, "second frame differs"
print("determinism ok: identical non-blank 1024-byte frames")
PY
