"""Boot the application, send a byte through QEMU's USART6, check the worker reply."""
import os
from pathlib import Path
import subprocess
import tempfile
import time


ROOT = Path(__file__).resolve().parents[1]


def main():
    subprocess.run(["bash", ROOT / "build.sh", "qemu"], check=True)
    image = Path(os.environ.get("RTOS_BUILD_DIR", ROOT / "build/qemu")) / "rtos"
    with tempfile.TemporaryDirectory() as work:
        debug = Path(work) / "gdb"
        serial = Path(work) / "serial"
        command = [os.getenv("LUCH_QEMU", "qemu-system-arm"), "-M", "netduinoplus2",
                   "-display", "none", "-monitor", "none", "-S", "-icount", "shift=0,sleep=on"]
        # stm32f405_soc wires USART[i] to serial_hd(i). Only backend 5 can
        # deliver our external 'Z'; the reply and IRQ-driven command count
        # below also check this mapping end to end.
        command += ["-serial", "null"] * 5 + ["-serial", f"unix:{serial},server=on,wait=off"]
        for address in ("0", "0x20000000"):
            command += ["-device", f"loader,file={image}.bin,addr={address},force-raw=on"]
        command += ["-gdb", f"unix:{debug},server=on,wait=off"]
        qemu = subprocess.Popen(command)
        try:
            for _ in range(100):
                if debug.exists() and serial.exists():
                    break
                time.sleep(.05)
            script = Path(work) / "demo.gdb"
            script.write_text(f"""set pagination off
python
import socket
import time
uart = socket.socket(socket.AF_UNIX)
uart.settimeout(3)
deadline = time.monotonic() + 3
while True:
    try:
        uart.connect({str(serial)!r})
        break
    except (FileNotFoundError, ConnectionRefusedError):
        if time.monotonic() >= deadline: raise
        time.sleep(.05)
end
target remote {debug}
watch *(unsigned int *)&'luch.static.control_jobs'
condition $bpnum *(unsigned int *)&'luch.static.control_jobs' == 4
set $jobs_watch = $bpnum
break __luch_runtime_error
break __luch_default_handler
continue
python
def value(name):
    return int(gdb.parse_and_eval("*(unsigned int *)&'luch.static." + name + "'"))
print({{name: value(name) for name in ('control_jobs','commands','inherited','last_reply','failure','telemetry_samples')}})
assert value('control_jobs') == 4 and value('commands') == 1
assert value('inherited') == 5 and value('last_reply') == 66
assert value('failure') == 0 and value('telemetry_samples') > 1
end
condition $jobs_watch *(unsigned int *)&'luch.static.control_jobs' == 10
python
assert uart.recv(1) == b'B', 'startup request failed'
uart.sendall(b'Z')
end
continue
python
assert value('control_jobs') == 10 and value('failure') == 0
assert value('last_reply') == 91 and value('commands') == 2
assert uart.recv(1) == b'[', 'USART6 request failed'
uart.close()
end
disconnect
""")
            subprocess.run([os.getenv("LUCH_GDB", "gdb-multiarch"), "-nx", "-batch",
                            f"{image}.elf", "-x", script], timeout=20, check=True)
        finally:
            qemu.terminate()
            try:
                qemu.wait(timeout=5)
            except subprocess.TimeoutExpired:
                qemu.kill()
                qemu.wait()
    print("PASS: periodic control, telemetry, USART6 RX interrupt, inherited priority and reply")


if __name__ == "__main__":
    main()
