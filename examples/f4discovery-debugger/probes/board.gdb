set pagination off
set confirm off
set breakpoint pending off
set remotetimeout 5
target extended-remote 127.0.0.1:3333
python
from pathlib import Path
import struct
cmd = gdb.execute
drive = Path.cwd().drive
if drive:
    cmd("set substitute-path /mnt/" + drive[0].lower() + " " + drive + "/")
def val(expr):
    return int(gdb.parse_and_eval(expr))
def mem(address, length):
    return bytes(gdb.selected_inferior().read_memory(address, length))
def enter(name):
    image = Path("../build/probes", name + ".bin").read_bytes()
    sp, start = struct.unpack_from("<II", image)
    assert sp == 0x20020000 and 0x20000000 < start < 0x20000000 + len(image) < sp
    cmd("file ../build/probes/" + name + ".elf")
    cmd('directory "' + (Path.cwd() / name).as_posix() + '"')
    assert val("(unsigned int)Reset_Handler") | 1 == start
    cmd("restore ../build/probes/" + name + ".bin binary 0x20000000")
    assert mem(0x20000000, len(image)) == image
    cmd("set $sp = %#x" % sp)
    cmd("set $pc = Reset_Handler")
def end_probe():
    # Stop before the terminal WFI after Reset_Handler publishes completion.
    code = cmd("disassemble Reset_Handler", to_string=True).splitlines()
    address, = [line.split()[0] for line in code if line.strip().endswith("wfi")]
    cmd("tbreak *" + address)
    cmd("continue")
    assert val("luch_program_state") == 2
def calls():
    cmd("tbreak main.luch:4")
    cmd("continue")
    assert val("value") == -3 and gdb.selected_frame().older().name() == "measure"
    cmd("backtrace 4")
    cmd("next")
    assert val("doubled") == -6
    cmd("finish")
    end_probe()
    assert val("answer") == -5
    print("PASS calls: value=-3, doubled=-6, answer=-5")
def watch():
    cmd("tbreak main")
    cmd("continue")
    cmd("watch total")
    for expected in [3, 8, 16]:
        cmd("continue")
        assert val("total") == expected and gdb.selected_frame().name() == "add"
    cmd("delete breakpoints")
    end_probe()
    print("PASS watch: total=3,8,16")
def interrupt():
    cmd("tbreak main.luch:7")
    cmd("continue")
    assert val("$xpsr") & 511 == 15 and val("hits") == 0
    cmd("backtrace 5")
    end_probe()
    assert val("$xpsr") & 511 == 0 and val("hits") == 1 and val("observed") == 1
    print("PASS interrupt: IPSR 15 -> 0, hits=1, observed=1")
cmd("monitor halt")
assert val("*(unsigned int*)0xe0042000") & 0xfff == 0x413
assert val("$xpsr") & 511 == 0
flash = Path("../build/f4discovery-debugger.bin").read_bytes()
assert mem(0x08000000, len(flash)) == flash
flash_sp, flash_entry = struct.unpack_from("<II", flash)
try:
    cmd("set *(unsigned int*)0xe000e010 = 0")
    cmd("set *(unsigned int*)0xe000ed04 = 0x02000000")
    for test in (calls, watch, interrupt):
        enter(test.__name__)
        test()
finally:
    cmd("delete breakpoints")
    cmd("file ../build/f4discovery-debugger.elf")
    cmd("set *(unsigned int*)0xe000ed08 = 0x08000000")
    cmd("set $sp = %#x" % flash_sp)
    cmd("set $pc = %#x" % (flash_entry & ~1))
    cmd("hbreak main.luch:71")
    for tick in (1, 2):
        cmd("continue")
        assert val("debug_ticks") == tick and val("leds") == tick << 12
    cmd("delete breakpoints")
    cmd("monitor resume")
    print("PASS flash: original image matched; debug_ticks 1 -> 2; resumed")
end
disconnect
