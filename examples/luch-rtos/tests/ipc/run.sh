#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -rf -- "$work"
}
trap cleanup EXIT
cp "$here/main.luch" "$root"/{config,ipc,kernel,port_hw}.luch "$work/"
# Start near wrap before boot; keep the two hardware timebases running
# continuously instead of writing the software clock from a debugger stop.
sed -i 's/^static clock: u32 = 0;/static clock: u32 = 0xfffffff6;/' "$work/kernel.luch"
grep -q '^static clock: u32 = 0xfffffff6;' "$work/kernel.luch"
RTOS_BUILD_DIR="$work/out" bash "$root/build.sh" qemu "$work/main.luch"
image="$work/out/rtos"
map="$image.map"
clock=$(awk '$NF ~ /kernel\$clock$/ {print "0x" $1}' "$map")
mailbox=$(awk '$NF == "luch.static.test_result" {print "0x" $1}' "$map")
[[ -n "$clock" && -n "$mailbox" ]]
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -icount shift=0,sleep=on -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
cat >"$work/check.gdb" <<EOF
set pagination off
target remote $work/gdb.sock
break __luch_runtime_error
break __luch_default_handler
continue
python
value = int(gdb.parse_and_eval('*(unsigned int*)$mailbox'))
assert value == 0x51cce55, 'IPC test site %d at %s' % (value, gdb.selected_frame())
assert int(gdb.parse_and_eval('*(unsigned int*)$clock')) < 1000, 'clock did not wrap'
print('PASS: FIFO/backpressure, ISR delivery/overflow, timers across tick wrap, request donation, timeout and stale reply')
end
disconnect
EOF
timeout 30 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/check.gdb"
