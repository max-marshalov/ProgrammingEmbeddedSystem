#!/usr/bin/env bash
# Загрузить RAM-образ через OpenOCD/GDB, снять UART и разобрать CCM.
#
# Требует уже запущенный OpenOCD:
#   openocd -f openocd/sdk11m-f427.cfg
#
# Использование:
#   host/run_ram.sh build/ram427-pll168-01_clock_ab/image.elf
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/.." && pwd)
ELF=${1:?usage: run_ram.sh <image.elf>}
PORT=${PORT:-/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0}
UART_LOG=${UART_LOG:-/tmp/sdk11m-uart.log}
CCM_DUMP=${CCM_DUMP:-/tmp/sdk11m-ccm.bin}
GDB_CCM_DUMP=/tmp/sdk11m-ccm.bin
CAPTURE_SECONDS=${CAPTURE_SECONDS:-25}

python3 "$HERE/capture.py" "$PORT" "$CAPTURE_SECONDS" > "$UART_LOG" &
CAP=$!
trap 'kill "$CAP" 2>/dev/null || true' EXIT

sleep 0.3
gdb -q -batch -x "$HERE/run_ram.gdb" "$ELF"

if [ "$CCM_DUMP" != "$GDB_CCM_DUMP" ] && [ -f "$GDB_CCM_DUMP" ]; then
    cp "$GDB_CCM_DUMP" "$CCM_DUMP"
fi

kill "$CAP" 2>/dev/null || true
wait "$CAP" 2>/dev/null || true

echo "--- UART ---"
tr -d '\000' < "$UART_LOG"
echo "--- TRACE ---"
if [ -f "$CCM_DUMP" ]; then
    python3 "$HERE/decode_trace.py" "$CCM_DUMP"
else
    echo "no CCM dump"
fi
