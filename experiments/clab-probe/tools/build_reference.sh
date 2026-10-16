#!/usr/bin/env bash
#
# build_reference.sh — сборка эталонного проекта SDK_cLAB из docs/vendor.
#
# Зачем. На сервисе cLab есть рабочий пример, и он собирается там же.
# Собрав его локально, получаем .bin, который заведомо работает, и
# базу для побайтового сравнения с нашими образами. Пока непонятно,
# в чём разница, любые догадки — пустые разговоры.
#
# Два режима:
#
#   ./tools/build_reference.sh gcc
#       arm-none-eabi-gcc + STM32F407VGTX_RAM.ld — как собирает сервис.
#       Полученные образы заведомо рабочие, это baseline.
#
#   ./tools/build_reference.sh clang
#       ТОТ ЖЕ исходный код, но нашим конвейером: clang + ld.lld +
#       ld/clab.ld. Это ступень Э1 лестницы — положительный контроль.
#       Работает значит тулчейн и скрипт линковки чисты, а виноват
#       наш код. Не работает — виноват конвейер сборки, и тогда
#       чинить надо не runtime компилятора, а конвейер сборки.
#
# Исходники в docs/vendor не меняются: сборка идёт в свой каталог.

set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
# tools -> clab-probe -> experiments -> корень репозитория
ROOT="$(cd "$HERE/../../.." && pwd)"
REF="$ROOT/docs/vendor/SDK_cLAB"
# tools -> clab-probe
HERE_BUILD="$(cd "$HERE/.." && pwd)"

if [[ ! -d "$REF" ]]; then
    echo "не найден эталонный проект: $REF" >&2
    echo "это сабмодуль; восстановить: git submodule update --init -- docs/vendor/SDK_cLAB" >&2
    exit 1
fi

TOOLCHAIN="${1:-gcc}"
OUT="${2:-$HERE_BUILD/build/reference}"

# Заголовки и библиотеки newlib нужны clang: сам он их не поставляет.
# Берём из установки arm-none-eabi-gcc — только заголовки и
# архивы, компилятором остаётся clang.
NEWLIB_PREFIX="${NEWLIB_PREFIX:-/usr/arm-none-eabi}"
NEWLIB_INC="$NEWLIB_PREFIX/include"
NEWLIB_LIB="$NEWLIB_PREFIX/lib/thumb/v7e-m+fp/hard"

case "$TOOLCHAIN" in
gcc)
    CC="${CC:-arm-none-eabi-gcc}"
    OBJCOPY="${OBJCOPY:-arm-none-eabi-objcopy}"
    SIZE="${SIZE:-arm-none-eabi-size}"
    ;;
clang)
    CC="${CC:-clang}"
    OBJCOPY="${OBJCOPY:-llvm-objcopy}"
    SIZE="${SIZE:-llvm-size}"
    ;;
*)
    echo "неизвестный тулчейн '$TOOLCHAIN' (ожидается gcc или clang)" >&2
    exit 1
    ;;
esac

command -v "$CC" >/dev/null || { echo "нет $CC" >&2; exit 1; }

# Флаги из .cproject: STM32F407VGTx, fpv4-sp-d16, float-abi hard.
CPUFLAGS="-mcpu=cortex-m4 -mthumb -mfpu=fpv4-sp-d16 -mfloat-abi=hard"

# clang требует явного triple: по умолчанию он собирает для хоста.
if [[ "$TOOLCHAIN" == clang ]]; then
    CPUFLAGS="--target=armv7em-none-eabihf $CPUFLAGS"
fi

# Включённые модули HAL — по умолчанию, без явных -D.
# HSE_VALUE=25000000 берётся из stm32f4xx_hal_conf.h: это частота
# кварца стенда, из которой SystemClock_Config считает PLL.
DEFINES="-DUSE_HAL_DRIVER -DSTM32F407xx"

INCLUDES=(
    -I"$REF/Core/Inc"
    -I"$REF/Drivers/CMSIS/Include"
    -I"$REF/Drivers/CMSIS/Device/ST/STM32F4xx/Include"
    -I"$REF/Drivers/STM32F4xx_HAL_Driver/Inc"
    -I"$REF/Drivers/STM32F4xx_HAL_Driver/Inc/Legacy"
)

if [[ "$TOOLCHAIN" == clang ]]; then
    INCLUDES+=(-isystem "$NEWLIB_INC")
fi

# Секции раздельные: без них --gc-sections не сможет выбросить
# неиспользуемое, и образ окажется заметно больше нужного.
COMMON="-ffunction-sections -fdata-sections"

SRCS=(
    "$REF/Core/Src/main.c"
    "$REF/Core/Src/gpio.c"
    "$REF/Core/Src/iwdg.c"
    "$REF/Core/Src/trace.c"
    "$REF/Core/Src/crc32.c"
    "$REF/Core/Src/system_stm32f4xx.c"
    "$REF/Core/Src/stm32f4xx_it.c"
    "$REF/Core/Src/stm32f4xx_hal_msp.c"
    "$REF/Core/Src/syscalls.c"
    "$REF/Core/Src/sysmem.c"
    # Имя файла стартапа на диске отличается от принятого в CubeIDE.
    "$REF/Core/Startup/startup_stm32f407vgtx.s"
)

HAL_SRCS=("$REF"/Drivers/STM32F4xx_HAL_Driver/Src/*.c)

build_variant() {
    local name="$1" opt="$2"

    # Сначала решаем, как называется вариант: от PARK зависит и имя
    # каталога, и его содержимое. Каталог создаём после этого, иначе
    # правки уедут в одно имя, а собранный образ окажется в другом.
    if [[ "${PARK:-0}" == 1 ]]; then
        name="$name-qemu"
    fi
    local dir="$OUT/$name"
    mkdir -p "$dir"
    echo "== сборка $name: $CC${opt:+ $opt} =="

    # Вендорный main.c не компилируется современным GCC:
    #     SDK_TRACE_Dump(&data, 4);
    # указатель передаётся туда, где ждётся uint32_t. В копии,
    # которая работает на сервере, там стоит приведение
    # (uint32_t)&data — значит вендорная копия просто старее.
    #
    # Сабмодуль не правим: он сторонний, под GPL, обновляется
    # отдельно. Вместо этого берём main.c копией и накладываем
    # единственную правку, чтобы воспроизвести серверную сборку.
    sed 's/SDK_TRACE_Dump(&data,/SDK_TRACE_Dump((uint32_t)\&data,/' \
        "$REF/Core/Src/main.c" > "$dir/main.c"

    # Для прогона в QEMU сброс процессора в конце мешает: QEMU не
    # моделирует VECTRESET осмысленно, а буферы CCM после него
    # обнулились бы и читать было бы нечего. Заменяем сброс на
    # парковку — ровно так же, как это делает наш probe_park.
    #
    # PARK=1 влияет только на этот экземпляр сборки; образ, который
    # уходит на стенд, собирается без него и уходит байт в байт
    # от проверенного.
    cp "$REF/Core/Src/trace.c" "$dir/trace.c"
    if [[ "${PARK:-0}" == 1 ]]; then
        sed -i 's/SCB->AIRCR = 0x05FA0004;/for (;;) { }/' "$dir/trace.c"
    fi

    local objs=()
    local src
    for src in "${SRCS[@]}" "${HAL_SRCS[@]}"; do
        if [[ "$src" == "$REF/Core/Src/main.c" ]]; then
            src="$dir/main.c"
        elif [[ "$src" == "$REF/Core/Src/trace.c" ]]; then
            src="$dir/trace.c"
        fi
        local obj="$dir/$(basename "${src%.*}").o"

        # Ассемблерный стартап: -Os и -fdata-sections до него не
        # доходят, clang ругается на неиспользованные аргументы.
        # Даём ему только архитектуру и определения.
        local extra="$COMMON"
        if [[ "$src" == *.s || "$src" == *.S ]]; then
            extra=""
        fi

        "$CC" $CPUFLAGS $DEFINES "${INCLUDES[@]}" $extra \
              $opt -c "$src" -o "$obj"
        objs+=("$obj")
    done

    link_variant "$dir" "${objs[@]}"
    "$OBJCOPY" -O binary "$dir/reference.elf" "$dir/reference.bin"
    "$SIZE" "$dir/reference.elf"
}

# Линковка. Соответствующие ветки намеренно различаются — это и есть
# предмет сравнения: один и тот же объектный код, два разных линковщика
# и два разных скрипта размещения.
link_variant() {
    local dir="$1"; shift
    if [[ "$TOOLCHAIN" == gcc ]]; then
        # Штатная линковка сервиса. Конфигурация Debug в .cproject
        # выбрана по умолчанию и линкует RAM-скриптом — это то, что
        # нужно cLab. Release линкует FLASH.ld (код во флеше), такой
        # образ сервис запустить не сможет: он грузит только в ОЗУ.
        arm-none-eabi-gcc $CPUFLAGS -T "$REF/STM32F407VGTX_RAM.ld" \
              -Wl,--gc-sections -Wl,-Map="$dir/reference.map" \
              "$@" -o "$dir/reference.elf"
        return
    fi

    # Наш конвейер. Два отличия от gcc-варианта, и оба по делу:
    #
    # 1. __libc_init_array. Стартап CubeIDE его вызывает, а ld.lld не
    #    знает про C++-конструкторы и символа не находит. Для чистого C
    #    он не нужен — инициализировать нечего. Заглушка объявлена в
    #    shim.c ниже.
    #
    # 2. libc/libgcc. trace.c зовёт vsprintf и strlen — это newlib,
    #    без него образ не собирается. Ссылка на архивы нужна только
    #    для разрешения символов; наш ld/clab.ld выбросит всё лишнее
    #    через --gc-sections.
    cat > "$dir/shim.c" <<'EOF'
/* Заглушка для ld.lld: стартап CubeIDE вызывает __libc_init_array,
   символ появляется только при сборке драйвером gcc. */
void __libc_init_array(void);
void __libc_init_array(void) { }
EOF
    "$CC" $CPUFLAGS -c "$dir/shim.c" -o "$dir/shim.o"

    # libgcc для __aeabi_* (деление, 64-битные помощники). Ищется у
    # arm-none-eabi-gcc: отдельного libgcc у clang для этой цели нет.
    local libgcc=""
    if command -v arm-none-eabi-gcc >/dev/null; then
        libgcc="$(arm-none-eabi-gcc -print-libgcc-file-name)"
    fi

    # 3. _Min_Stack_Size / _Min_Heap_Size. CubeMX-скрипты объявляют их
    #    с заглавной буквы, наш clab.ld — со строчной. На них ссылается
    #    sysmem.c из эталонных исходников. Связываем через --defsym,
    #    чтобы не тащить в наш скрипт соглашение CubeMX: собственному
    #    рантайму эти символы не нужны, они нужны только чужому коду.
    ld.lld -T "$HERE_BUILD/ld/clab.ld" \
           --gc-sections -Map="$dir/reference.map" \
           --defsym=_Min_Stack_Size=_min_stack_size \
           --defsym=_Min_Heap_Size=_min_heap_size \
           "$@" "$dir/shim.o" \
           -L"$NEWLIB_LIB" -lc -lm \
           ${libgcc:+-L"$(dirname "$libgcc")" -l:$(basename "$libgcc")} \
           -o "$dir/reference.elf"
}

case "$TOOLCHAIN" in
gcc)
    # debug — как в конфигурации Debug, без оптимизации.
    # os    — как в Release, но всё равно с RAM-скриптом.
    build_variant debug ""
    build_variant os "-Os"
    ;;
clang)
    # Один вариант: -Os, как у Release. Различие между gcc и clang
    # мы ищем, а не между уровнями оптимизации.
    build_variant clang-os "-Os"
    ;;
esac

echo
echo "Готово:"
for d in "$OUT"/*/; do
    [[ -f "$d/reference.bin" ]] || continue
    printf '  %s  %s байт\n' "$d/reference.bin" "$(stat -c%s "$d/reference.bin")"
done