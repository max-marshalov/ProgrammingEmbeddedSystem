#!/bin/sh
# Compile the flash profile and pin the register values that can silently swap.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
COMPILER=${COMPILER:-$ROOT/../../compiler/dist/linux/luch/bin/luch}
LLVM_NM=${LLVM_NM:-llvm-nm}
OUT=${TMPDIR:-/tmp}/doom-flash-build-$$
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT"
grep -q "0x04405419" "$ROOT/src/platform_flash.luch"
grep -q "0x00009402" "$ROOT/src/platform_flash.luch"
grep -q "I2C1 + 0x14" "$ROOT/src/platform_flash.luch"
grep -q "I2C1 + 0x18" "$ROOT/src/platform_flash.luch"
grep -q "0x0400u16" "$ROOT/src/platform_flash.luch"
grep -q "0x40u8" "$ROOT/src/platform_flash.luch"
grep -q "0xE0001004" "$ROOT/src/platform_flash.luch"
grep -q "0x1000840C" "$ROOT/src/platform_flash.luch"
grep -q "0x10008430" "$ROOT/src/platform_flash.luch"
grep -q "0x10008440" "$ROOT/src/platform_flash.luch"
grep -q "@write_volatile_u8(FRAME_BASE" "$ROOT/src/platform_flash.luch"
grep -Fq "0x81,0xFF,0xA1,0xA6" "$ROOT/src/platform_flash.luch"
grep -q "wait_cycles(168000u32)" "$ROOT/src/platform_flash.luch"
grep -q "wait_cycles(336000u32)" "$ROOT/src/platform_flash.luch"
grep -q "wait_cycles(1680000u32)" "$ROOT/src/platform_flash.luch"
grep -q "@read_volatile_u32(DWT_CYCCNT)" "$ROOT/src/platform_flash.luch"
grep -q "0x10000004" "$ROOT/src/entry_flash.luch"
grep -q "0x1000846C" "$ROOT/src/entry_flash.luch"
INIT_LINE=$(grep -n "if !platform.init()" "$ROOT/src/entry_flash.luch" | cut -d: -f1)
MAP_LINE=$(grep -n "auto_map > 1u32" "$ROOT/src/entry_flash.luch" | cut -d: -f1)
test "$INIT_LINE" -lt "$MAP_LINE"
"$COMPILER" "$ROOT/src/main.luch" --profile flash --llvm-bin /usr/bin -o "$OUT/flash.bin"
test -s "$OUT/flash.elf"
"$LLVM_NM" "$OUT/flash.elf" | grep -q " T luch_main$"
echo "ok: flash build + register pins"
