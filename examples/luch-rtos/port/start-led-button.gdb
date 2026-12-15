set pagination off
set confirm off
set remotetimeout 5
python
import os
import time
from pathlib import Path
import gdb

root = Path("examples/luch-rtos/build/f4discovery")
names = ("led-button", "mutex", "queue", "critical", "tick-check", "fault-check")
name = os.getenv("RTOS_DISCOVERY_DEMO", "led-button")
assert name in names, names
directory = root / name
image = (directory / "rtos.bin").read_bytes()
sp = int.from_bytes(image[:4], "little")
reset = int.from_bytes(image[4:8], "little")
assert sp == 0x20020000 and reset & 1 and 0x20000000 <= (reset & ~1) < 0x20000000 + len(image) <= sp - 2048
gdb.execute('file "' + (directory / "rtos.elf").as_posix() + '"')
gdb.execute("target extended-remote " + os.getenv("RTOS_GDB_SERVER", "127.0.0.1:3333"))
cpu = gdb.selected_inferior()
def word(address):
    return int.from_bytes(bytes(cpu.read_memory(address, 4)), "little")
try:
    assert word(0xe0042000) & 0xfff == 0x413, "expected STM32F405/407 family"
    assert word(0x40023808) & 0xfc == 0, "demo requires HSI and AHB divider 1"
    assert not any(word(0xe000e100 + i*4) for i in range(3)), "start from firmware with external IRQs disabled"
    if word(0xe000ed08) == 0x20000000:
        # Match the running demo before using its idle thread and warm handoff.
        for candidate in (root / n / "rtos.elf" for n in names):
            if not candidate.is_file(): continue
            gdb.execute('symbol-file "' + candidate.as_posix() + '"')
            size = int(gdb.parse_and_eval('(unsigned int)&_sdata')) - 0x20000000
            contents = candidate.with_suffix(".bin").read_bytes()
            if 0 < size <= len(contents) and bytes(cpu.read_memory(0x20000000, size)) == contents[:size]:
                print("Running Discovery image:", candidate.parent.name)
                break
        else:
            raise RuntimeError("unrecognized SRAM image; press RESET to start from Flash")
        flash_reset = word(0x08000004)
        assert flash_reset & 1 and 0x08000000 <= flash_reset < 0x08100000
        gdb.execute("tbreak rt_idle")
        gdb.execute("continue")
        assert word(0xe000ed04) & 511 == 0
        gdb.execute("thbreak *" + hex(flash_reset & ~1))
        gdb.execute("set $pc = rtos_resume_flash")
        gdb.execute("continue")
        gdb.execute('symbol-file "' + (directory / "rtos.elf").as_posix() + '"')
    assert word(0xe000ed04) & 511 == 0, "expected Thread mode"
    assert 0x08000000 <= int(gdb.parse_and_eval('$pc')) < 0x08100000, "expected installed Flash application"
except Exception:
    gdb.execute("monitor resume")
    gdb.execute("disconnect")
    raise
gdb.execute("set $primask = 1")
gdb.execute("set $faultmask = 0")
cpu.write_memory(0xe000e010, bytes(4))
cpu.write_memory(0xe000ed04, (0x0a000000).to_bytes(4, "little"))
if name == "fault-check":
    old_cfsr, old_hfsr = word(0xe000ed28), word(0xe000ed2c)
cpu.write_memory(0x20000000, image)
assert bytes(cpu.read_memory(0x20000000, len(image))) == image
lo = int(gdb.parse_and_eval("(unsigned)&_sbss"))
hi = int(gdb.parse_and_eval("(unsigned)&_ebss"))
assert 0x20000000 + len(image) <= lo <= hi <= 0x2001f800
cpu.write_memory(lo, bytes(hi-lo))
gdb.execute("set $control = 0")
gdb.execute("set $sp = 0x20020000")
gdb.execute("set $basepri = 0")
gdb.execute("set $pc = Reset_Handler")
gdb.execute("monitor resume")
if name != "led-button":
    time.sleep(2)
    gdb.execute("monitor halt")
    try:
        def metric(field):
            # ModuleResolver encodes each component as <length>_<name>;
            # the 9 is len("discovery"), independent of module load order.
            symbol = "'luch.static.__module$9_discovery$" + field + "'"
            return word(int(gdb.parse_and_eval("(unsigned int*)&" + symbol)))
        if name == "fault-check":
            gdb.execute("maintenance flush register-cache")
            fault = gdb.parse_and_eval("rtos_fault")
            print(gdb.execute("p/x rtos_fault", to_string=True))
            site = int(gdb.parse_and_eval("(unsigned)&fault_test_site")) & ~1
            assert int(fault["magic"]) == 0x4c464c54 and int(fault["task_id"]) == 2
            assert int(fault["exception"]) in (3, 6) and int(fault["cfsr"]) & (1 << 16)
            assert int(fault["exception"]) == 6 or int(fault["hfsr"]) & (1 << 30)
            assert int(fault["frame_valid"]) == 1 and int(fault["pc"]) == site
            assert int(fault["exc_return"]) == 0xfffffffd
            assert int(gdb.parse_and_eval("$pc")) == int(gdb.parse_and_eval("(unsigned)&rtos_fault_park")) & ~1
            # Resume this known UDF fixture in Thread mode for the normal warm handoff.
            dest = int(gdb.parse_and_eval("(unsigned)&fault_test_finished")) & ~1
            cpu.write_memory(int(fault["psp"]) + 24, dest.to_bytes(4, "little"))
            for addr, old in [(0xe000ed28, old_cfsr), (0xe000ed2c, old_hfsr)]:
                cpu.write_memory(addr, (word(addr) & ~old).to_bytes(4, "little"))
            gdb.execute("set $r0 = rtos_fault.msp")
            gdb.execute("set $r1 = rtos_fault.exc_return")
            gdb.execute("set $pc = fault_test_exception_return")
            print("PASS Discovery: UDF in task 2, saved PC matches fault_test_site")
        elif name == "tick-check":
            address = int(gdb.parse_and_eval("(unsigned int*)&'luch.static.result'"))
            values = [word(address+i*4) for i in range(7)]
            print("Discovery: reloads, elapsed, queue, sleep, timer lost, immediate completion mask, done:", values)
            assert values == [5,5,1,1,4,3,1], values
            assert word(0x40000000) & 1, "TIM2 disabled"
            previous = word(0x40000024)
            gdb.execute("monitor resume")
            time.sleep(.05)
            gdb.execute("monitor halt")
            assert word(0x40000000) & 1, "TIM2 stopped"
            frozen = word(0x40000024)
            assert frozen != previous, "TIM2 did not advance while running"
            time.sleep(.1)
            assert word(0x40000024) == frozen, "TIM2 advanced during debugger halt"
            print("PASS Discovery: five periods accounted, both waits completed, TIM2 frozen during debug halt")
        else:
            assert metric("passes") >= 1 and metric("failure") == 0 and word(0x40020c14) & 0xf000 == 0x1000, "demo did not reach green"
            print("PASS Discovery", name, "rounds", metric("passes"))
    finally:
        gdb.execute("monitor resume")
gdb.execute("disconnect")
end
