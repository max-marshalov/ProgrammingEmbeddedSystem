#!/bin/sh
# Short QEMU video smoke test: compile probe_video, check the SRAM buffer does
# not overlap the image, record 8 frames and validate the GIF dimensions.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_BIN=${LUCH_LLVM_BIN:-/usr/bin}
QEMU=${LUCH_QEMU:-/usr/bin/qemu-system-arm}
FFMPEG=${FFMPEG:-ffmpeg}
LLVM_NM=${LLVM_NM:-llvm-nm}
FFPROBE=${FFPROBE:-ffprobe}
OUT=${TMPDIR:-/tmp}/doom-video-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

"$COMPILER" "$ROOT/src/main.luch" --profile qemu --feature probe \
    --feature probe_video --llvm-bin "$LLVM_BIN" -o "$OUT/video.bin"

end=$("$LLVM_NM" "$OUT/video.elf" | awk '$3 == "_ebss" { print $1 }')
[ -n "$end" ] || { echo "FAIL: _ebss not found" >&2; exit 1; }
python3 - "$end" <<'PY'
import sys
end = int(sys.argv[1], 16)
if end >= 0x2001C000:
    raise SystemExit(f"FAIL: BSS ends at 0x{end:08x}, video buffer starts at 0x2001C000")
PY

python3 "$ROOT/tools/capture_video.py" \
    --scene e1m1-spawn --frames 8 --format gif --out-dir "$OUT" --keep-raw \
    --compiler "$COMPILER" --llvm-bin "$LLVM_BIN" --qemu "$QEMU" \
    --ffmpeg "$FFMPEG"

python3 - "$OUT/e1m1-spawn.raw" <<'PY'
import sys
raw = open(sys.argv[1], "rb").read()
if len(raw) != 8 * 8192:
    raise SystemExit(f"FAIL: raw size {len(raw)}, expected 65536")
frames = [raw[i:i + 8192] for i in range(0, len(raw), 8192)]
if frames[0] == frames[-1]:
    raise SystemExit("FAIL: first and last frames are identical")
for i, frame in enumerate(frames):
    pixels = sum(1 for byte in frame if byte)
    if pixels < 100:
        raise SystemExit(f"FAIL: frame {i} is blank ({pixels} pixels)")
PY

info=$("$FFPROBE" -v error -select_streams v:0 \
    -show_entries stream=width,height,nb_frames -of csv=p=0 "$OUT/e1m1-spawn.gif")
[ "$info" = "512,256,8" ] || {
    echo "FAIL: unexpected GIF stream: $info" >&2
    exit 1
}
echo "ok: video ebss=0x$end gif=$info"
