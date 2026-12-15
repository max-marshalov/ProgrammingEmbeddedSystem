set pagination off
set confirm off
set remotetimeout 5
python
import os
import time
from pathlib import Path

def word(address):
    return int.from_bytes(bytes(gdb.selected_inferior().read_memory(address, 4)), "little")

def sym(name):
    return int(gdb.parse_and_eval("(unsigned int)&" + name))

def store(address, value):
    gdb.selected_inferior().write_memory(address, value.to_bytes(4, "little"))

def used(address):
    area = bytes(gdb.selected_inferior().read_memory(address, 2048))
    for offset in range(0, 2048, 4):
        if area[offset:offset+4] != b"\xa5"*4:
            return 2048 - offset
    return 0

def symbols(path):
    gdb.execute('file "' + path.as_posix() + '"')

def reg(name):
    return int(gdb.parse_and_eval("$" + name))

flash = Path(os.environ["RTOS_FLASH_ELF"]).resolve()
sram = Path(os.environ["RTOS_TEST_ELF"]).resolve()
demo = os.getenv("RTOS_TEST_KIND", "port-test") == "demo"
original = flash.with_suffix(".bin").read_bytes()
binary = sram.with_suffix(".bin")
image = binary.read_bytes()
assert 8 < len(image) <= 0x1f800, "image overlaps reserved MSP watermark"
assert int.from_bytes(image[:4], "little") == 0x20020000
reset = int.from_bytes(image[4:8], "little")
assert reset & 1 and 0x20000000 <= (reset & ~1) < 0x20000000 + len(image)
symbols(flash)
gdb.execute("target extended-remote " + os.getenv("RTOS_GDB_SERVER", "127.0.0.1:3333"))
try:
    assert word(0xe0042000) & 0xfff == 0x413, "expected STM32F405/407 family"
    assert word(0x40023808) & 0xfc == 0, "expected HSI with AHB divider 1"
    assert 0x08000000 <= reg("pc") < 0x08000000 + len(original)
    assert word(0xe000ed04) & 511 == 0, "handoff requires Thread mode"
    assert bytes(gdb.selected_inferior().read_memory(0x08000000, len(original))) == original, "installed Flash differs"
    print("Original Flash image matched, debug_ticks =", word(sym("debug_ticks")))
except:
    gdb.execute("monitor resume")
    gdb.execute("disconnect")
    raise
symbols(sram)
handoff = sym("rtos_resume_flash") & ~1
if demo:
    # This fixture expects the installed blink to leave USART6 and IRQ71 off.
    # Preserve the pin settings even if GPIOC was originally clock-gated.
    assert word(0xe000e108) & 0x80 == 0 and word(0x40023844) & 0x20 == 0
gdb.execute("set $primask = 1")
gdb.execute("set $faultmask = 0")
store(0xe000e010, 0)
store(0xe000ed04, 0x0a000000)
if demo:
    ahb, apb = word(0x40023830), word(0x40023844)
    store(0x40023830, ahb | 4)
    pads = {addr: word(addr) for addr in [0x40020800, 0x4002080c, 0x40020820]}
    sw = {addr: word(addr) for addr in [0xe000e444, 0xe000ed20]}
    gdb.selected_inferior().write_memory(0x2001f800, b"\xa5"*2048)
# Use the memory-transfer API directly so only this SRAM range is written.
gdb.selected_inferior().write_memory(0x20000000, image)
assert bytes(gdb.selected_inferior().read_memory(0x20000000, len(image))) == image
lo = int(gdb.parse_and_eval("(unsigned)&_sbss"))
hi = int(gdb.parse_and_eval("(unsigned)&_ebss"))
assert 0x20000000 + len(image) <= lo <= hi <= 0x2001f800
gdb.selected_inferior().write_memory(lo, bytes(hi-lo))
gdb.execute("set $control = 0")
gdb.execute("set $sp = 0x20020000")
gdb.execute("set $basepri = 0")
gdb.execute("set $pc = Reset_Handler")
if demo:
    # Free run; the first stop occurs after all sampled control periods.
    gdb.execute("monitor resume")
    time.sleep(2.5)
    gdb.execute("monitor halt")
    gdb.execute("maintenance flush register-cache")
    desc = word(sym("rtos_status"))
    assert 0x20000000 <= desc <= 0x2001ffe8
    stats = [word(desc+i*4) for i in range(6)]
    metrics = {}
    for name in "control_jobs commands telemetry_samples last_reply inherited failure wake_max critical_max".split():
        metrics[name] = word(sym("'luch.static." + name + "'"))
    print("Discovery demo", metrics, "port", stats, "PSP watermarks", [used(stats[3]+2048*i) for i in range(5)], "MSP watermark", used(0x2001f800))
    # Stop in a known task, after the measurement and before restoring peripherals.
    gdb.Breakpoint("rt_idle")
    gdb.execute("continue")
    store(0xe000e188, 0x80)
    store(0x4001140c, 0)
    store(0xe000e288, 0x80)
    for address, value in {**pads, **sw}.items():
        store(address, value)
    store(0x40023844, apb)
    store(0x40023830, ahb)
else:
    for label in ("rtos_test_pass", "rtos_test_fail", "__luch_runtime_error", "__luch_default_handler"):
        gdb.Breakpoint(label)
    gdb.execute("continue")
    result = reg("pc") == (sym("rtos_test_pass") & ~1)
    count = word(sym("test_descriptor") + 8)
    cycles = word(sym("test_descriptor") + 4)
    iters = [word(sym("test_passes") + 4*i) for i in (2, 3)]
    print("Discovery port-test:", result, "preemptions", count, "max switch cycles", cycles, "task iterations", iters)
assert word(0xe000ed04) & 511 == 0, "stopped in Handler mode; inspect before recovery"
gdb.execute("delete breakpoints")
symbols(flash)
ticks = sym("debug_ticks")
assert 0x20000000 <= ticks <= 0x2001fffc and ticks % 4 == 0
gdb.execute("watch *(unsigned int*)" + hex(ticks))
gdb.execute("set $pc = " + hex(handoff))
gdb.execute("continue")
first = word(ticks)
gdb.execute("continue")
second = word(ticks)
gdb.execute("delete breakpoints")
gdb.execute("monitor resume")
gdb.execute("disconnect")
assert (second-first) & 0xffffffff == 1, (first, second)
print("Flash firmware resumed, debug_ticks", first, "->", second)
if demo:
    assert metrics['control_jobs'] >= 100 and metrics['commands'] >= 1 and metrics['last_reply'] == 66 and metrics['inherited'] == 5 and not metrics['failure']
    assert stats[1] > 0 and stats[2] >= 100 and stats[4:] == [0, 1]
else:
    assert result and count >= 12 and cycles > 0 and min(iters) >= 1
end
