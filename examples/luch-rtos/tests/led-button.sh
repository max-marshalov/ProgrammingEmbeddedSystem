#!/usr/bin/env bash
# The F405 model has no GPIO model. Redirect IDR/BSRR to two spare SRAM words.
set -euo pipefail
app=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
pid=
cleanup() {
    if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
    rm -rf -- "$work"
}
trap cleanup EXIT
cp "$app"/{config,kernel,port_hw,discovery}.luch "$work/"
sed -e 's/0x40020010/0x2001c000/' -e 's/0x40020c18/0x2001c004/' \
    -e 's/fn rtos_tick() { k.tick(); }/fn rtos_tick() { k.tick(); test_input(k.now()); }/' \
    "$app/led_button.luch" > "$work/main.luch"
grep -q 'BUTTON_INPUT:.*0x2001c000' "$work/main.luch"
grep -q 'LED_WRITE:.*0x2001c004' "$work/main.luch"
grep -Fq 'test_input(k.now());' "$work/main.luch"
cat >> "$work/main.luch" <<'LUCH'
fn test_input(t: u32) {
    let level: u32 = 0;
    if (t >= 300 && t < 310) || (t >= 710 && t < 770) ||
       (t >= 1180 && t < 2000) || (t >= 2200 && t < 2260) { level = 1; }
    @write_volatile_u32(BUTTON_INPUT, level);
    if t >= 3310 { @trap(); }
}
LUCH
RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu "$work/main.luch"
image="$work/out/rtos"
"${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
    -icount shift=0,sleep=on -device "loader,file=$image.bin,addr=0,force-raw=on" \
    -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
    -gdb "unix:$work/gdb.sock,server=on,wait=off" &
pid=$!
for i in {1..100}; do [[ -S "$work/gdb.sock" ]] && break; sleep .05; done
clock=$(awk '$NF ~ /kernel\$clock$/ {print "0x" $1}' "$image.map")
[[ -n "$clock" ]]
cat >"$work/check.gdb" <<EOF
set pagination off
target remote $work/gdb.sock
python
assert int(gdb.parse_and_eval('(unsigned)&_ebss')) <= 0x2001c000 < 0x2001c008 <= int(gdb.parse_and_eval('(unsigned)&_estack')) - 2048
end
watch *(unsigned int*)0x2001c004
break __luch_runtime_error
break __luch_default_handler
python
track = []
pulses = []
while True:
    gdb.execute('continue', to_string=True)
    tick = int(gdb.parse_and_eval('*(unsigned int*)$clock'))
    if tick >= 3310: break
    assert gdb.selected_frame().name() not in ('__luch_default_handler', '__luch_runtime_error'), tick
    write = int(gdb.parse_and_eval('*(unsigned int*)0x2001c004'))
    lamp = write & 0xe000
    if lamp and (not track or track[-1][1] != lamp): track.append((tick, lamp))
    if write == 0x1000: pulses.append(tick)
assert [lamp for tick,lamp in track] == [0x2000,0x4000,0x8000,0x2000,0x4000,0x8000,0x2000], track
expected = [0,500,850,975,1100,2715,3215]
assert all(abs(tick-target) <= 6 for (tick,_),target in zip(track,expected)), track
assert len(pulses) == 4 and all(abs(tick-i*1000) <= 3 for i,tick in enumerate(pulses)), pulses
print('PASS: lamp transitions',track,'heartbeat',pulses)
end
disconnect
EOF
timeout 30 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/check.gdb"
