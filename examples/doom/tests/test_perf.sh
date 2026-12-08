#!/bin/sh
# M7 host benchmark. This is x86 host timing, not the 168 MHz target.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
OUT=${TMPDIR:-/tmp}/doom-perf-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
"$COMPILER" "$ROOT/src/host_render.luch" -o "$OUT/render.ll"
clang -O2 -Wno-override-module "$OUT/render.ll" "$ROOT/host/render_bench.c" -o "$OUT/bench"
"$OUT/bench" "$ROOT/assets/doom_assets.bin" 100
