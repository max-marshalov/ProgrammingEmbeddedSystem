#!/usr/bin/env bash
set -euo pipefail

EXAMPLE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
QEMU="${LUCH_QEMU:-qemu-system-arm}"
GDB="${LUCH_GDB:-gdb-multiarch}"
GDB_PORT="${GDB_PORT:-1234}"
IMAGE="$EXAMPLE_DIR/build/f4discovery-debugger.bin"
ELF="$EXAMPLE_DIR/build/f4discovery-debugger.elf"

bash "$EXAMPLE_DIR/build.sh"

cd "$EXAMPLE_DIR"
"$QEMU" -M netduinoplus2 -display none -serial none -monitor none -S \
    -gdb "tcp:127.0.0.1:$GDB_PORT" \
    -device "loader,file=$IMAGE,addr=0,force-raw=on" \
    -device "loader,file=$IMAGE,addr=0x08000000,force-raw=on" \
    >/tmp/f4discovery-qemu.log 2>&1 &
QEMU_PID=$!
trap 'kill "$QEMU_PID" 2>/dev/null || true; wait "$QEMU_PID" 2>/dev/null || true' EXIT
sleep 1

"$GDB" -nx -q -iex "set auto-load off" --batch "$ELF" \
    -ex "target remote 127.0.0.1:$GDB_PORT" -x "$EXAMPLE_DIR/verify.gdb"
