#!/usr/bin/env bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
compiler=$(cd "$here/../../../../compiler" && pwd)
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
cp "$here/main.luch" "$here/../../"{config,kernel,port_hw}.luch "$work/"
llvm=${LUCH_LLVM_BIN:-/usr/lib/llvm-23/bin}
run_checks() {
    java -jar "${LUCH_JAR:-$compiler/target/compiler-0.1.0-SNAPSHOT.jar}" "$work/main.luch" \
      --profile qemu --llvm-bin "$llvm" --runtime "$compiler/runtime" -o "$work/check.bin"
    PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="$compiler/tools" timeout 20 python3 - "$work" <<'PY'
import sys
from pathlib import Path
from qemu_examples import observe
directory = Path(sys.argv[1])
state, error, fault = observe(directory / "check.bin", directory / "check.elf")
if state != 2 or error not in (0, None) or fault != 0:
    raise SystemExit(f"firmware checks failed: state={state}, error={error}, fault={fault}")
PY
}
run_checks
echo "PASS: fixed priorities, FIFO, PI chain/multiple owners, semaphore/timeout ordering and context guards"

# Substitute the application limits in a private module tree, exercising the
# same kernel/IPC/port sources with a smaller real configuration in the emulator.
cp "$here/../config/main.luch" "$here/../../"{port_hw,ipc}.luch "$work/"
sed -i -E -e '/MAX_TASKS:/s/= [0-9]+;/= 3;/' -e '/MAX_SEMAPHORES:/s/= [0-9]+;/= 2;/' \
    -e '/MAX_MUTEXES:/s/= [0-9]+;/= 1;/' -e '/MAX_QUEUES:/s/= [0-9]+;/= 1;/' \
    -e '/MAX_TIMERS:/s/= [0-9]+;/= 1;/' -e '/MESSAGE_BYTES:/s/= [0-9]+;/= 3;/' "$work/config.luch"
run_checks
echo "PASS: reduced task, synchronization, queue, timer and message limits"
