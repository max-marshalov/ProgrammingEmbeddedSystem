#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
app=$(cd "$here/../.." && pwd)
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -rf -- "$work"
}
trap cleanup EXIT
cp "$here/main.luch" "$app"/{config,kernel,port_hw}.luch "$work/"
RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu "$work/main.luch"
image="$work/out/rtos"
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -icount shift=0,sleep=on \
    -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
cat >"$work/check.gdb" <<EOF
set pagination off
target remote $work/gdb.sock
break rt_task_return
break __luch_runtime_error
break __luch_default_handler
break rt_panic
continue
python
assert gdb.selected_frame().name() == "rt_task_return", gdb.selected_frame()
print("PASS: FIFO across four real PendSV switches, lone yield, three ticks without rotation, nested PRIMASK")
end
disconnect
EOF
timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/check.gdb"
