#!/bin/sh
# Checks the Tetris game model on the host and, when a toolchain is present, on ARM/QEMU.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
REPO=$(CDPATH= cd -- "$ROOT/../.." && pwd)
COMPILER=${COMPILER:-$REPO/compiler/dist/linux/luch/bin/luch}
LLVM=${LUCH_LLVM_BIN:-}
QEMU=${LUCH_QEMU:-}
OUT=${TMPDIR:-/tmp}/tetris-check-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"

if [ ! -x "$COMPILER" ]; then
    echo "compiler not found: $COMPILER (build the compiler package first)" >&2
    exit 1
fi

cp "$ROOT/game.luch" "$ROOT/input.luch" "$OUT/"

if command -v clang >/dev/null 2>&1; then
    cat > "$OUT/host.luch" <<'LUCH'
import game; import input;
fn result() -> u32 { let g: u32 = game.self_test(); if g != 0 { return g; }
    let k: u32 = input.self_test(); if k != 0 { return 100 + k; } return 0; }
LUCH
    cat > "$OUT/test.c" <<'C'
#include <stdint.h>
#include <stdlib.h>
uint32_t luch_result(void);
void __luch_runtime_error(int n) { exit(100 + n); }
int main(void) { return (int)luch_result(); }
C
    "$COMPILER" "$OUT/host.luch" -o "$OUT/host.ll"
    for level in -O0 -O2; do
        clang "$level" "$OUT/host.ll" "$OUT/test.c" -o "$OUT/host$level"
        "$OUT/host$level"
        echo "host $level ok"
    done
else
    echo "SKIP host: clang unavailable"
fi

if [ -n "$LLVM" ] && [ -n "$QEMU" ]; then
    cp "$ROOT/engine-check.luch" "$OUT/main.luch"
    "$COMPILER" "$OUT/main.luch" --profile qemu --llvm-bin "$LLVM" -o "$OUT/engine.bin"
    python3 "$REPO/compiler/runtime/tests/qemu_probe.py" --qemu "$QEMU" \
        --bin "$OUT/engine.bin" --elf "$OUT/engine.elf" --state 2
    echo "qemu ok"
else
    echo "SKIP qemu: set LUCH_LLVM_BIN and LUCH_QEMU"
fi

if [ -n "$LLVM" ]; then
    "$COMPILER" "$ROOT/main.luch" --profile flash --llvm-bin "$LLVM" -o "$OUT/game-flash.bin"
    echo "flash ok: $(wc -c < "$OUT/game-flash.bin") bytes"
else
    echo "SKIP flash: set LUCH_LLVM_BIN"
fi
