#!/usr/bin/env bash
# Observe hardware wraps and software ticks over the same masked interval.
set -euo pipefail
root=$(cd "$(dirname "$0")/../../.." && pwd)
app="$root/examples/luch-rtos"
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -rf -- "$work"
}
trap cleanup EXIT
cp "$app"/{config,kernel,port_hw}.luch "$work/"
cat > "$work/main.luch" <<'LUCH'
import kernel as k;
import port_hw as port;
static observed: u32 = 0;
fn rtos_descriptor() -> u32 { return port.descriptor(); }
fn rtos_select() -> u32 { return k.select_next(); }
fn rtos_tick() { k.tick(); }
fn rtos_entry(id: u32) {
    let mask: u32 = @irq_save();
    let before: u32 = k.now();
    let clear: u32 = @read_volatile_u32(0xe000e010);
    let wraps: u32 = 0;
    while wraps < 5 {
        if (@read_volatile_u32(0xe000e010) & 0x10000) != 0 { wraps = wraps + 1; }
    }
    @irq_restore(mask); @dsb(); @isb();
    @write_volatile_u32(@addr_of(observed), (wraps << 16) | (k.now() - before));
    while true { k.task_sleep(100); }
}
fn main() {
    if !k.init() || k.task_create(4) != 2 || k.start() != 2 || !port.start(16000) { @trap(); }
}
LUCH
RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu "$work/main.luch"
image="$work/out/rtos"
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -icount shift=0,sleep=off -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
cat > "$work/test.gdb" <<EOF
target remote $work/gdb.sock
watch *(unsigned int *)&'luch.static.observed'
break __luch_runtime_error
break __luch_default_handler
continue
python
value = int(gdb.parse_and_eval("*(unsigned int *)&'luch.static.observed'"))
print("SysTick wraps while masked:", value >> 16, " ticks reported:", value & 65535)
assert value == (5 << 16) + 1, hex(value)
end
disconnect
EOF
timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/test.gdb"
