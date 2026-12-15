"""Verify linked SRAM images against the board startup and interrupt ABI."""
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess


ROOT = Path(__file__).resolve().parents[1]
LLVM = Path(os.getenv("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin"))
PORT = {name: int(value) for name, value in re.findall(
    r"pub const (PORT_\w+): u32 = (\d+);", (ROOT / "config.luch").read_text(encoding="utf-8"))}
MIN_MSP_BYTES = 2048  # independent linker contract in compiler/runtime/qemu.ld


def verify(board, vectors):
    directory = ROOT / "build" / board
    subprocess.run([shutil.which("bash") or "bash", (ROOT / "build.sh").as_posix(), board],
                   env={**os.environ, "RTOS_BUILD_DIR": directory.as_posix()}, check=True)
    binary = (directory / "rtos.bin").read_bytes()
    table = struct.unpack_from(f"<{vectors}I", binary)
    output = subprocess.check_output([LLVM / "llvm-nm", "--defined-only", directory / "rtos.elf"],
                                     text=True)
    symbols = {parts[2]: int(parts[0], 16) for line in output.splitlines()
               if len(parts := line.split()) == 3}
    assert table[0] == 0x20020000 and symbols["__vector_table"] == 0x20000000
    assert symbols["_ebss"] <= table[0] - MIN_MSP_BYTES
    arena, end = symbols["rtos_arena"], symbols["rtos_arena_end"]
    assert symbols["_sbss"] <= arena < end <= symbols["_ebss"] and arena % 8 == 0
    assert end - arena == PORT["PORT_TASK_SLOTS"] * PORT["PORT_STACK_BYTES"]
    assert all(not addr or addr & 1 and 0x20000000 <= (addr & ~1) < 0x20000000 + len(binary)
               for addr in table[1:])
    for index, handler in [(1, "Reset_Handler"), (11, "rtos_svc"), (14, "rtos_pendsv"),
                           (15, "__luch_irq_15"), (87, "__luch_irq_87")]:
        assert table[index] == symbols[handler] | 1
        assert table[index] != table[2], f"default handler in vector {index}"
    assert table[7:11] == (0,) * 4 and table[13] == 0
    assert table[3:7] == (symbols["rtos_capture_fault"] | 1,) * 4
    assert table[3] != table[2]
    # Ethernet and DCMI exist on the F407/F427 and are reserved on the F405.
    assert all(bool(table[i]) == (board != "qemu") for i in [77, 78, 94])
    if board == "sdk1":
        assert table[104:106] == (0, 0) and table[106] != 0
    print(f"PASS {board}: vectors, SRAM bounds, MSP, SVC, PendSV, SysTick, USART6")


if __name__ == "__main__":
    for target, size in [("qemu", 98), ("f4discovery", 98), ("sdk1", 107)]:
        verify(target, size)
