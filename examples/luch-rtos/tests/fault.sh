#!/usr/bin/env bash
set -euo pipefail
app=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -rf -- "$work"
}
trap cleanup EXIT
RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu --fault-check
image="$work/out/fault-check/rtos"
for mode in 0 1 2 3 4 5 6 7; do
    socket="$work/qemu-$mode.sock"
    "${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
        -device "loader,file=$image.bin,addr=0,force-raw=on" \
        -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
        -gdb "unix:$socket,server=on,wait=off" &
    pid=$!
    for i in {1..100}; do [[ -S "$socket" ]] && break; sleep .05; done
    timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" \
        -ex "target remote $socket" -ex "set \$mode = $mode" -x "$app/tests/fault.gdb"
    kill "$pid"
    wait "$pid" || true
    pid=
done
