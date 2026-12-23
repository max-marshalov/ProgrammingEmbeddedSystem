#!/usr/bin/env bash
set -euo pipefail

PORT="${1:-3334}"
pkill -TERM -f "luch_debug.py.*--serve[ =]$PORT" 2>/dev/null || true
pkill -TERM -f "qemu-system-arm.*netduinoplus2.*firmware.bin" 2>/dev/null || true
