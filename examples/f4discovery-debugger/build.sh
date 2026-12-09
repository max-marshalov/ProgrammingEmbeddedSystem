#!/usr/bin/env bash
set -euo pipefail

EXAMPLE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$EXAMPLE_DIR/../.." && pwd)"
LLVM_BIN="${LUCH_LLVM_BIN:-/usr/lib/llvm-23/bin}"
LUCH_JAR="${LUCH_JAR:-$ROOT_DIR/compiler/target/compiler-0.1.0-SNAPSHOT.jar}"
BUILD_DIR="$EXAMPLE_DIR/build"
RUNTIME_DIR="$EXAMPLE_DIR/runtime"

CLANG="$LLVM_BIN/clang"
LD_LLD="$LLVM_BIN/ld.lld"
OBJCOPY="$LLVM_BIN/llvm-objcopy"
DWARFDUMP="${LUCH_DWARFDUMP:-$LLVM_BIN/llvm-dwarfdump}"

for tool in "$CLANG" "$LD_LLD" "$OBJCOPY"; do
    if [[ ! -x "$tool" ]]; then
        echo "Missing LLVM 23.1 tool: $tool" >&2
        exit 1
    fi
    version="$("$tool" --version 2>&1)"
    if [[ ! "$version" =~ 23\.1(\.[0-9]+)? ]]; then
        echo "LLVM 23.1 is required: $tool" >&2
        echo "$version" >&2
        exit 1
    fi
done
if ! command -v "$DWARFDUMP" >/dev/null; then
    echo "Missing DWARF verifier: $DWARFDUMP (set LUCH_DWARFDUMP)" >&2
    exit 1
fi
if [[ ! -f "$LUCH_JAR" ]]; then
    echo "Missing compiler JAR: $LUCH_JAR" >&2
    exit 1
fi

mkdir -p "$BUILD_DIR"
java -jar "$LUCH_JAR" "$EXAMPLE_DIR/main.luch" --profile flash -g -o "$BUILD_DIR/main.ll"

COMMON=(
    --target=armv7em-none-eabihf -mcpu=cortex-m4 -mthumb
    -mfpu=fpv4-sp-d16 -mfloat-abi=hard -ffreestanding -fno-builtin
    -fno-stack-protector -ffunction-sections -fdata-sections
)

"$CLANG" "${COMMON[@]}" -O0 -x ir -c "$BUILD_DIR/main.ll" -o "$BUILD_DIR/main.o"
"$CLANG" "${COMMON[@]}" -DLUCH_DEBUG_CFI=1 -Os -std=c11 -g -gdwarf-4 \
    -c "$RUNTIME_DIR/startup.c" -o "$BUILD_DIR/startup.o"
"$CLANG" "${COMMON[@]}" -Os -g -gdwarf-4 \
    -c "$RUNTIME_DIR/vectors.S" -o "$BUILD_DIR/vectors.o"

"$LD_LLD" -T "$RUNTIME_DIR/flash.ld" --gc-sections --no-undefined \
    -z dead-reloc-in-nonalloc=.debug_*=0xffffffff \
    -z dead-reloc-in-nonalloc=.debug_ranges=0xfffffffe \
    -z dead-reloc-in-nonalloc=.debug_loc=0xfffffffe \
    -o "$BUILD_DIR/linked.elf" \
    "$BUILD_DIR/main.o" "$BUILD_DIR/startup.o" "$BUILD_DIR/vectors.o"
"$OBJCOPY" \
    --strip-unneeded-symbol=__aeabi_unwind_cpp_pr0 \
    --strip-unneeded-symbol=__aeabi_unwind_cpp_pr1 \
    "$BUILD_DIR/linked.elf" "$BUILD_DIR/f4discovery-debugger.elf"
"$OBJCOPY" -O binary \
    "$BUILD_DIR/f4discovery-debugger.elf" "$BUILD_DIR/f4discovery-debugger.bin"

python3 - "$BUILD_DIR/f4discovery-debugger.elf" "$BUILD_DIR/f4discovery-debugger.bin" <<'PY'
import struct
import sys
from pathlib import Path

elf = Path(sys.argv[1]).read_bytes()
image = Path(sys.argv[2]).read_bytes()
assert elf[:6] == b"\x7fELF\x01\x01", "expected little-endian ELF32"
assert struct.unpack_from("<H", elf, 18)[0] == 40, "expected ARM ELF"
assert len(image) >= 8, "empty firmware"
stack, reset = struct.unpack_from("<II", image, 0)
entry = struct.unpack_from("<I", elf, 24)[0]
assert stack == 0x20020000, hex(stack)
assert reset == entry and reset & 1, (hex(reset), hex(entry))
assert 0x08000000 <= (reset & ~1) < 0x08000000 + len(image), hex(reset)
print(f"image: {len(image)} bytes, SP={stack:#010x}, RESET={reset:#010x}")
PY

"$DWARFDUMP" --verify "$BUILD_DIR/f4discovery-debugger.elf"
