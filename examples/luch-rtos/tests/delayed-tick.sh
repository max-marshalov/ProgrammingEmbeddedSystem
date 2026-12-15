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
RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu "$app/tick_check.luch"
image="$work/out/rtos"
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -icount shift=0,sleep=on -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
cat > "$work/check.gdb" <<EOF
target remote $work/gdb.sock
watch ((unsigned int*)&'luch.static.result')[6]
condition \$bpnum ((unsigned int*)&'luch.static.result')[6] == 1
break __luch_runtime_error
break __luch_default_handler
continue
python
values = [int(gdb.parse_and_eval("((unsigned int*)&'luch.static.result')[%d]" % i)) for i in range(7)]
assert values == [5,5,1,1,4,3,1], values
print("PASS: delayed SysTick, sleep and queue deadlines, coalesced periodic timer", values)
end
disconnect
EOF
timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/check.gdb"
