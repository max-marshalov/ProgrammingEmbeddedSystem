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
cp "$app"/{config,kernel,port_hw,ipc}.luch "$work/"
# The QEMU SoC lacks GPIOA/GPIOD. Replace only the board input/output addresses.
sed -e 's/0x40020010/0x2001c000/' -e 's/0x40020c18/0x2001c004/' "$app/discovery.luch" > "$work/discovery.luch"
grep -q 'BUTTON_INPUT:.*0x2001c000' "$work/discovery.luch"
grep -q 'LED_WRITE:.*0x2001c004' "$work/discovery.luch"
for name in mutex queue critical; do
    sed '/fn rtos_tick()/c\fn rtos_tick() { k.tick(); let t: u32 = k.now(); if t == 2000 { @write_volatile_u32(0x2001c000,1); } if t == 2150 { @write_volatile_u32(0x2001c000,0); } if t == 4500 { @trap(); } }' "$app/$name.luch" > "$work/main.luch"
    grep -Fq 'if t == 4500 { @trap(); }' "$work/main.luch"
    RTOS_BUILD_DIR="$work/out" bash "$app/build.sh" qemu "$work/main.luch"
    image="$work/out/rtos"
    passes=$(awk '$NF ~ /discovery\$passes$/ {print "0x" $1}' "$image.map")
    clock=$(awk '$NF ~ /kernel\$clock$/ {print "0x" $1}' "$image.map")
    [[ "$passes" =~ ^0x[[:xdigit:]]+$ && "$clock" =~ ^0x[[:xdigit:]]+$ ]]
    "${LUCH_QEMU:-qemu-system-arm}" -M netduinoplus2 -display none -serial none -monitor none -S \
        -icount shift=0,sleep=on -device "loader,file=$image.bin,addr=0,force-raw=on" \
        -device "loader,file=$image.bin,addr=0x20000000,force-raw=on" \
        -gdb "unix:$work/$name.sock,server=on,wait=off" &
    pid=$!
    for i in {1..100}; do [[ -S "$work/$name.sock" ]] && break; sleep .05; done
    cat > "$work/check.gdb" <<EOF
set pagination off
target remote $work/$name.sock
python
assert int(gdb.parse_and_eval('(unsigned)&_ebss')) <= 0x2001c000 < 0x2001c008 <= int(gdb.parse_and_eval('(unsigned)&_estack')) - 2048
end
watch *(unsigned int*)$passes
set \$pass_watch = \$bpnum
condition \$pass_watch *(unsigned int*)$passes >= 1
break __luch_runtime_error
break __luch_default_handler
continue
python
def word(address): return int(gdb.parse_and_eval('*(unsigned int*)' + hex(address)))
assert word($passes) == 1 and word(0x2001c004) & 0xf000 == 0x1000
end
condition \$pass_watch *(unsigned int*)$passes >= 2
continue
python
assert word($passes) == 2 and word(0x2001c004) & 0xf000 == 0x1000, (word($passes), word($clock), hex(word(0x2001c004)), word(0x2001c000))
print('PASS $name: startup and debounced button replay')
end
disconnect
EOF
    timeout 20 "${LUCH_GDB:-gdb-multiarch}" -nx -batch "$image.elf" -x "$work/check.gdb"
    kill "$pid" || true; wait "$pid" || true; pid=
done
