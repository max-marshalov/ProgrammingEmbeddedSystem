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
    *) echo "usage: $0 {qemu|sdk1|f4discovery} [entry.luch | --selftest | --port-test | --fault-check | --led-button | --mutex | --queue | --critical | --tick-check]" >&2; exit 2 ;;
esac
entry=${2:-"$here/main.luch"}
out="${RTOS_BUILD_DIR:-$here/build/$target}"
extra=()
case "$entry" in
    --selftest)
        [[ "$target" == sdk1 ]] || { echo "selftest requires sdk1" >&2; exit 2; }
        entry="$here/selftest.luch"
        out="$out/selftest"
        extra=("$out/console.o" "$out/registers.o")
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
        --profile "$profile" -o "$out/app.ll"
    "$llvm/clang" "${flags[@]}" -Os -c "$out/app.ll" -o "$out/app.o"
fi
"$llvm/clang" "${flags[@]}" -Os -g -c "$compiler/runtime/startup.c" -o "$out/startup.o"
"$llvm/clang" "${flags[@]}" -Os -g -mno-implicit-float -c "$here/port/fault.c" -o "$out/fault.o"
"$llvm/clang" "${flags[@]}" -D"$chip" -g -c "$here/port/context.S" -o "$out/context.o"
"$llvm/clang" "${flags[@]}" -D"$chip" -g -c "$here/port/vectors.S" -o "$out/vectors.o"
# The lower 128 KiB of contiguous SRAM are shared by F405/F407/F427.
"$llvm/ld.lld" -T "$compiler/runtime/qemu.ld" --wrap=luch_main --gc-sections \
    --no-undefined -Map="$out/rtos.map" -o "$out/rtos.elf" \
    "$out/startup.o" "$out/vectors.o" "$out/fault.o" "$out/context.o" "$out/app.o" "${extra[@]}"
"$llvm/llvm-objcopy" -O binary "$out/rtos.elf" "$out/rtos.bin"
"$llvm/llvm-size" "$out/rtos.elf"
