set pagination off
set confirm off
set architecture armv7e-m
set remotetimeout 20
python
import os
import time
from pathlib import Path
import serial

root = Path("examples/luch-rtos/build/sdk1")
uart_path = os.environ["RTOS_UART"]
gdb.execute("target extended-remote " + os.getenv("RTOS_GDB_SERVER", "127.0.0.1:3333"))
cpu = gdb.selected_inferior()

def word(address):
    return int.from_bytes(bytes(cpu.read_memory(address, 4)), "little")

def address(name):
    return int(gdb.parse_and_eval("(unsigned int*)&" + name))

def reg(name):
    return int(gdb.parse_and_eval("$" + name))

def run_for(seconds):
    gdb.execute("monitor resume")
    time.sleep(seconds)
    gdb.execute("monitor halt")
    gdb.execute("maintenance flush register-cache")

def stop_in_thread():
    # A timed debug halt can sample SysTick/PendSV instead of the task.
    for _ in range(10):
        if word(0xe000ed04) & 511 == 0:
            return
        run_for(.003)
    raise RuntimeError("CPU stayed in Handler mode at " + hex(reg("pc")))

def boot(name, warm=False):
    path = root / name
    image = (path / "rtos.bin").read_bytes()
    sp, pc = (int.from_bytes(image[i:i+4], "little") for i in (0, 4))
    assert sp == 0x20020000 and pc & 1 and 0x20000000 <= (pc & ~1) < 0x20000000 + len(image) <= sp - 2048
    if not warm:
        gdb.execute("monitor reset halt")
        gdb.execute("maintenance flush register-cache")
        assert word(0x40023808) & 0xfc == 0, "expected HSI with AHB divider 1"
    assert word(0xe000ed04) & 511 == 0, "boot requires Thread mode"
    gdb.execute("set $primask = 1")
    gdb.execute("set $control = 0")
    gdb.execute("set $basepri = 0")
    gdb.execute("set $faultmask = 0")
    gdb.execute('file "' + (path / "rtos.elf").as_posix() + '"')
    cpu.write_memory(0x20000000, image)
    assert bytes(cpu.read_memory(0x20000000, len(image))) == image
    gdb.execute("set $sp = " + hex(sp))
    gdb.execute("set $pc = " + hex(pc & ~1))

try:
    identity = word(0xe0042000)
    assert identity & 0xfff == 0x419, hex(identity)
    flash_vectors = bytes(cpu.read_memory(0x08000000, 8))
    flash_pc = int.from_bytes(flash_vectors[4:], "little")
    assert flash_pc & 1 and 0x08000000 <= flash_pc < 0x08200000
except Exception:
    gdb.execute("monitor resume")
    gdb.execute("disconnect")
    raise

try:
    print("SDK1 DBGMCU_IDCODE", hex(identity))
    boot("port-test")
    run_for(.2)
    stop_in_thread()
    passes = [word(address("test_passes") + 4*i) for i in (2, 3)]
    switches = word(address("test_descriptor") + 8)
    assert min(passes) > 0 and switches >= 12 and reg("pc") == address("rtos_test_pass") & ~1
    print("PASS SDK1 register context, task iterations", passes, "switches", switches)

    for warm in (False, True):
        if warm:
            stop_in_thread()
        boot("tick-check", warm)
        result = address("'luch.static.result'")
        cpu.write_memory(result, bytes(28))  # require fresh results on both boots
        run_for(.2)
        values = [word(result + 4*i) for i in range(7)]
        assert values == [5, 5, 1, 1, 4, 3, 1], values
        assert word(0x40000000) & 1, "TIM2 must be live across SRAM re-entry"
        print("PASS SDK1 delayed tick, warm =", warm, values)

    boot("fault-check")
    run_for(.2)
    fault = gdb.parse_and_eval("rtos_fault")
    assert reg("pc") == address("rtos_fault_park") & ~1
    assert int(fault["magic"]) == 0x4c464c54 and int(fault["task_id"]) == 2
    assert int(fault["cfsr"]) & 0x10000 and int(fault["frame_valid"]) == 1
    assert int(fault["pc"]) == address("fault_test_site") & ~1
    print("PASS SDK1 task UDF", gdb.execute("p/x rtos_fault", to_string=True).strip())

    boot("")
    with serial.Serial(uart_path, 115200, timeout=3, write_timeout=3) as uart:
        # The FTDI can still deliver bytes from before reset or GPIO setup.
        # Drain the bridge with USART6 configured but before any task can TX.
        gdb.execute("tbreak *rtos_svc")
        gdb.execute("continue")
        assert reg("pc") == address("rtos_svc") & ~1
        time.sleep(.1)
        uart.reset_input_buffer()
        gdb.execute("monitor resume")
        startup = uart.read(1)
        assert startup == b"B", ("expected startup byte B", startup)
        uart.write(b"Z")
        assert uart.read(1) == b"[", "wrong reply to external Z"
        time.sleep(.5)
        gdb.execute("monitor halt")
    names = ("control_jobs", "telemetry_samples", "commands", "last_reply", "inherited", "failure")
    values = {name: word(address("'luch.static." + name + "'")) for name in names}
    assert values["control_jobs"] >= 40 and values["telemetry_samples"] >= 50, values
    assert [values[k] for k in names[2:]] == [2, 91, 5, 0], values
    print("PASS SDK1 USART6 B, Z -> [;", values)
finally:
    gdb.execute("monitor reset run")
    time.sleep(.25)
    gdb.execute("monitor halt")
    gdb.execute("maintenance flush register-cache")
    try:
        pc = reg("pc")
        assert bytes(cpu.read_memory(0x08000000, 8)) == flash_vectors and 0x08000000 <= pc < 0x08200000, hex(pc)
        print("SDK1 installed Flash running at", hex(pc))
    finally:
        gdb.execute("monitor resume")
        gdb.execute("disconnect")
end
