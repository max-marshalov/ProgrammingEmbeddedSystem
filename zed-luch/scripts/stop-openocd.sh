#!/usr/bin/env bash
set -euo pipefail

pkill -TERM -f "openocd.*f4discovery" 2>/dev/null || true
