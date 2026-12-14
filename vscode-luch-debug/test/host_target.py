"""Owned external QEMU test server for the VS Code Extension Host test."""
import os
import sys
import tempfile
from pathlib import Path
from qemu_session import ELF, LLVM, ROOT

sys.path.insert(0, str(ROOT / "compiler/tools"))
from luch_debug import emulator, prepare_image, tool

with tempfile.TemporaryDirectory() as directory:
    work = Path(directory)
    prepare_image(ELF, ELF.with_suffix(".bin"), work, tool(Path(LLVM) / "llvm-objcopy"))
    with emulator(tool(os.getenv("LUCH_QEMU", "qemu-system-arm")), work, 0) as (_, port):
        print(port, flush=True)
        sys.stdin.buffer.read(1)
