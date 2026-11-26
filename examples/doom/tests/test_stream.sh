#!/bin/sh
# Stream 8 full-walkthrough frames over gdb and verify the MP4 contract.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
OUT=${TMPDIR:-/tmp}/doom-stream-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
python3 "$ROOT/tools/capture_stream.py" --frames 8 --format mp4 --out-dir "$OUT"
ffprobe -v error -select_streams v:0 -count_frames \
  -show_entries stream=width,height,nb_read_frames -of csv=p=0 \
  "$OUT/full-walkthrough.mp4" | grep -qx '512,256,8'
