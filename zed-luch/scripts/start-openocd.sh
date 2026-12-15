#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CONFIG="${1:-$ROOT/examples/f4discovery-debugger/openocd.cfg}"

if [[ ! -f "$CONFIG" ]]; then
  echo "Missing OpenOCD config: $CONFIG" >&2
  exit 1
fi

cd "$(dirname "$CONFIG")"
exec "${LUCH_OPENOCD:-openocd}" -f "$CONFIG"
