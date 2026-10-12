#!/usr/bin/env bash
#
# run_qemu.sh — прогон образа в QEMU и чтение буферов CCM.
#
# Механика загрузки. Сервис cLab кладёт образ в ОЗУ по 0x2000D000 и
# запускает его, взяв SP и PC из первых двух слов образа. QEMU так
# не умеет: ключ -kernel с сырым .bin грузит образ по адресу 0x0,
# и процессор стартует с нулевой векторной таблицы, что даёт
# "Lockup: can't escalate 3 to HardFault".
#
# Поэтому образ грузится дважды: один раз по 0x00000000, чтобы
# сработал штатный сброс QEMU, и второй раз по 0x2000D000, где он
# действительно исполняется. Так воспроизводится именно тот механизм,
# который использует cLab.
#
# Порядок запуска. QEMU стартует БЕЗ -S и работает сам: программа
# доходит до probe_park и зависает в нём. Только после этого
# подключается gdb — он останавливает процессор и снимает дамп.
# Обратный порядок не работает: с -S команда `continue` в gdb
# возвращается немедленно, не дожидаясь точки остановки.
#
# Монитор QEMU для чтения не годится: pmemsave отдаёт файл, но
# удобнее и повторяемее один раз снять дамп через gdb
# и разобрать его tools/clab_decode.py.
#
# Использование: tools/run_qemu.sh <probe.bin> <probe.elf> [пометка]

set -euo pipefail

BIN="${1:?нужен путь к .bin}"
ELF="${2:?нужен путь к .elf}"
STATE="${3:-}"

OUT_DIR="$(dirname "$BIN")"
SOCK="$(mktemp -u /tmp/clabprobe-gdb.XXXXXX.sock)"
DUMP="${OUT_DIR}/ccm-qemu.bin"

SETTLE=1.5   # секунд на выполнение программы до подключения gdb

# Адрес загрузки берём из ELF, а не задаём константой.
#
# Он разный у профилей: clab.ld кладёт образ по 0x2000D000, а
# qemu.ld — по 0x20000000. Захардкоженное значение работало только
# потому, что сборка qemu когда-то молча брала скрипт clab.ld;
# после исправления этого образ грузился не туда и падал в
# голом коде, а трасса оставалась пустой.
# Адрес берём из заголовка секции в выводе llvm-objdump: у него
# формат стабильный и однозначный, в отличие от колонок readelf,
# где нужное поле стоит за словом PROGBITS.
LOAD_ADDR="$(llvm-objdump -h "$ELF" \
             | awk '$2 == ".isr_vector" { print $4; exit }')"
if [[ ! "$LOAD_ADDR" =~ ^[0-9a-fA-F]+$ ]]; then
    echo "не удалось определить адрес .isr_vector в $ELF" >&2
    exit 1
fi
LOAD_ADDR="0x$LOAD_ADDR"
echo "== загрузка образа по $LOAD_ADDR (профиль из скрипта линковки) =="

cleanup() {
    if [[ -n "${QEMU_PID:-}" ]] && kill -0 "$QEMU_PID" 2>/dev/null; then
        kill "$QEMU_PID" 2>/dev/null || true
        wait "$QEMU_PID" 2>/dev/null || true
    fi
    rm -f "$SOCK" "${OUT_DIR}/gdb.cmds"
}
trap cleanup EXIT

qemu-system-arm \
    -M netduinoplus2 \
    -display none \
    -gdb "unix:$SOCK,server,nowait" \
    -device "loader,file=$BIN,addr=0x00000000,force-raw=on" \
    -device "loader,file=$BIN,addr=$LOAD_ADDR,force-raw=on" \
    >/dev/null 2>"${OUT_DIR}/qemu.log" &
QEMU_PID=$!

for _ in $(seq 1 50); do
    [[ -S "$SOCK" ]] && break
    sleep 0.1
done
if [[ ! -S "$SOCK" ]]; then
    echo "QEMU не поднял gdb-сокет" >&2
    cat "${OUT_DIR}/qemu.log" >&2 || true
    exit 1
fi

# Даём программе отработать и зависнуть в probe_park.
sleep "$SETTLE"

# При подключении gdb останавливает процессор. Если программа
# зависла не в probe_park, а где-то ещё — backtrace покажет где.
cat > "${OUT_DIR}/gdb.cmds" <<EOF
target remote $SOCK
echo \n--- где остановились ---\n
info registers pc sp
backtrace
dump binary memory $DUMP 0x10000000 0x10010000
detach
quit
EOF

gdb -q -batch -x "${OUT_DIR}/gdb.cmds" "$ELF" 2>&1 | sed 's/^/  /' || true

cleanup
trap - EXIT

if [[ ! -s "$DUMP" ]]; then
    echo "Не удалось снять дамп CCM." >&2
    cat "${OUT_DIR}/qemu.log" >&2 || true
    exit 1
fi

echo "== дамп CCM: $DUMP ($(stat -c%s "$DUMP") байт) =="
echo

uv run "$(dirname "$0")/clab_decode.py" "$DUMP" --source qemu ${STATE:+--state "$STATE"}