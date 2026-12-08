#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")/.." && pwd)
bash "$here/build.sh" qemu --port-test
image="${RTOS_BUILD_DIR:-$here/build/qemu}/port-test/rtos"
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -f "$work/gdb.sock" "$work/context.gdb"
    rmdir "$work"
}
trap cleanup EXIT
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
cat >"$work/context.gdb" <<EOF
set pagination off
target remote $work/gdb.sock
break rtos_test_pass
break rtos_test_fail
break __luch_runtime_error
break __luch_default_handler
continue
python
assert gdb.selected_frame().name() == 'rtos_test_pass', gdb.selected_frame()
switches = int(gdb.parse_and_eval('((unsigned int *)&test_descriptor)[2]'))
counts = [int(gdb.parse_and_eval('((unsigned int *)&test_passes)[%d]' % i)) for i in [2,3]]
assert switches >= 12 and min(counts) > 0
print('PASS: %d preemptions, r4-r11 and s0-s31 verified on both PSP stacks, iterations %s' % (switches, counts))
end
disconnect
EOF
timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/context.gdb"
