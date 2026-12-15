#!/usr/bin/env bash
# SRAM images keep installed Flash firmware intact on the two physical boards.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
compiler="$here/../../compiler"
target=${1:-qemu}
case "$target" in
    qemu) chip=RTOS_F405; profile=qemu ;;
    sdk1) chip=RTOS_F427; profile=flash ;;
    f4discovery) chip=RTOS_F407; profile=flash ;;
    *) echo "usage: $0 {qemu|sdk1|f4discovery} [entry.luch | --viewer | --selftest | --selftest-debug | --port-test | --fault-check | --led-button | --mutex | --queue | --critical | --tick-check]" >&2; exit 2 ;;
esac
entry=${2:-"$here/main.luch"}
out="${RTOS_BUILD_DIR:-$here/build/$target}"
extra=()
luch_flags=()
link_flags=()
live_flags=()
case "$entry" in
    --selftest|--selftest-debug)
        [[ "$target" == sdk1 ]] || { echo "selftest requires sdk1" >&2; exit 2; }
        out="$out/${entry#--}"
        if [[ "$entry" == --selftest-debug ]]; then live_flags=(-DRTOS_LIVE); fi
        entry="$here/selftest.luch"
        extra=("$out/console.o" "$out/registers.o")
        ;;
    --viewer)
        [[ "$target" == f4discovery ]] || { echo "--viewer requires f4discovery" >&2; exit 2; }
        out="$out/viewer"
        entry="$here/viewer.luch"
        live_flags=(-DRTOS_LIVE)
        luch_flags=(--feature discovery_viewer)
        ;;
    --led-button|--mutex|--queue|--critical|--tick-check)
        if [[ "$target" != f4discovery && ! ( "$target" == sdk1 && "$entry" == --tick-check ) ]]; then
            echo "$entry is not supported on $target" >&2
            exit 2
        fi
        name=${entry#--}
        entry="$here/${name//-/_}.luch"
        out="$out/$name"
        ;;
esac
if ((${#live_flags[@]})); then
    mkdir -p "$here/build"
    cp "$compiler/runtime/rtos_debug.luch" "$here/build/rtos_debug.luch"
    luch_flags+=(-g --feature rtos_viewer)
    # Mark discarded functions in DWARF so GDB can distinguish their ranges.
    link_flags=(-z 'dead-reloc-in-nonalloc=.debug_*=0xffffffff'
                -z dead-reloc-in-nonalloc=.debug_ranges=0xfffffffe
                -z dead-reloc-in-nonalloc=.debug_loc=0xfffffffe)
fi
llvm="${LUCH_LLVM_BIN:-/usr/lib/llvm-23/bin}"
flags=(--target=armv7em-none-eabihf -mcpu=cortex-m4 -mthumb -mfpu=fpv4-sp-d16
       -mfloat-abi=hard -ffreestanding -fno-builtin -fno-stack-protector
       -ffunction-sections -fdata-sections)
mkdir -p "$out"
if ((${#extra[@]})); then
    "$llvm/clang" "${flags[@]}" -Os -g -c "$here/selftest/console.c" -o "${extra[0]}"
    "$llvm/clang" "${flags[@]}" -g -c "$here/selftest/registers.S" -o "${extra[1]}"
fi
if [[ "$entry" == --port-test || "$entry" == --fault-check ]]; then
    out="$out/${entry#--}"; mkdir -p "$out"
    fixture=context-test
    if [[ "$entry" == --fault-check ]]; then fixture=fault-test; fi
    "$llvm/clang" "${flags[@]}" -g -c "$here/port/$fixture.S" -o "$out/app.o"
else
    java -jar "${LUCH_JAR:-$compiler/target/compiler-0.1.0-SNAPSHOT.jar}" "$entry" \
        --profile "$profile" "${luch_flags[@]}" -o "$out/app.ll"
    "$llvm/clang" "${flags[@]}" -Os -c "$out/app.ll" -o "$out/app.o"
fi
if ((${#live_flags[@]})); then
    # Luch has no foreign function declarations. Bind the debug-only port hook at link time.
    "$llvm/llvm-objcopy" '--weaken-symbol=luch___module$6_kernel$live_hook' "$out/app.o"
    build_id=$(python3 -c 'import uuid; print(",".join(map(str,uuid.uuid4().bytes)))')
    "$llvm/clang" "${flags[@]}" -D"$chip" -Os -g -fstandalone-debug -fno-eliminate-unused-debug-types -mno-implicit-float -fno-strict-aliasing "-DRTDV_BUILD_ID=$build_id" \
        "-DRTDV_EVENT_CAPACITY=${RTDV_EVENT_CAPACITY:-256}" "-DRTDV_SNAPSHOT_HZ=${RTDV_SNAPSHOT_HZ:-10}" \
        -c "$here/selftest/live.c" -o "$out/live.o"
    extra+=("$out/live.o")
    link_flags+=(-T "$here/selftest/live.ld")
fi
"$llvm/clang" "${flags[@]}" "${live_flags[@]}" -Os -g -c "$compiler/runtime/startup.c" -o "$out/startup.o"
"$llvm/clang" "${flags[@]}" "${live_flags[@]}" -Os -g -mno-implicit-float -c "$here/port/fault.c" -o "$out/fault.o"
"$llvm/clang" "${flags[@]}" "${live_flags[@]}" -D"$chip" -g -c "$here/port/context.S" -o "$out/context.o"
"$llvm/clang" "${flags[@]}" -D"$chip" -g -c "$here/port/vectors.S" -o "$out/vectors.o"
# The lower 128 KiB of contiguous SRAM are shared by F405/F407/F427.
"$llvm/ld.lld" -m armelf -T "$compiler/runtime/qemu.ld" --wrap=luch_main --gc-sections \
    --no-undefined "${link_flags[@]}" -Map="$out/rtos.map" -o "$out/rtos.elf" \
    "$out/startup.o" "$out/vectors.o" "$out/fault.o" "$out/context.o" "$out/app.o" "${extra[@]}"
"$llvm/llvm-objcopy" -O binary "$out/rtos.elf" "$out/rtos.bin"
"$llvm/llvm-size" "$out/rtos.elf"
