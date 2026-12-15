"""GDB commands for the opt-in Luch Cortex-M4F RTOS diagnostics module."""

import hashlib
import importlib.util
import json
import os
from pathlib import Path
import struct
import tempfile

import gdb


RAM_START = 0x20000000
RAM_END = RAM_START + 128 * 1024
FLASH_START = 0x08000000
FLASH_END = FLASH_START + 1024 * 1024  # STM32F407VG
MAGIC = 0x4C525453
TASK_CAPACITY = 8
TRACE_CAPACITY = 64
TASK_FIELDS = ("id", "state", "base_priority", "priority", "wait", "timeout",
               "stack_low", "stack_high", "saved_sp", "context_format", "wait_kind")
EVENT_FIELDS = ("seq", "tick", "kind", "object_id", "arg0", "arg1", "cpu")
STATES = {1: "READY", 2: "RUNNING", 3: "BLOCKED"}
EVENTS = ("UNKNOWN", "TASK_CREATE", "TASK_DELETE", "READY", "SWITCH", "BLOCK",
          "WAKE", "PRIORITY_CHANGE", "MUTEX_WAIT", "MUTEX_LOCK", "MUTEX_UNLOCK",
          "ISR_ENTER", "ISR_EXIT", "JOB_RELEASE", "JOB_COMPLETE", "SNAPSHOT",
          "TRACE_LOSS", "CRITICAL_ENTER", "CRITICAL_EXIT", "RESOURCE_CREATE", "RESOURCE_DELETE")


def fail(message):
    raise gdb.GdbError("rtos: " + message)


def matches_with_erased_padding(stream, header, vma, file_offset, expected, actual):
    """GDB downloads sections. OpenOCD can leave erased bytes at their alignment boundaries."""
    table_offset, = struct.unpack_from("<I", header, 32)
    stride, count = struct.unpack_from("<HH", header, 46)
    if not table_offset or stride != 40 or not count or len(actual) != len(expected):
        return False
    stream.seek(table_offset)
    table = stream.read(stride * count)
    if len(table) != stride * count:
        return False
    sections = []
    for _, kind, flags, addr, offset, size, _, _, align, _ in struct.iter_unpack("<10I", table):
        start = addr - vma
        if not flags & 2 or not size or start >= len(expected) or start + size <= 0:
            continue
        if kind == 8 or start < 0 or start + size > len(expected) or offset != file_offset + start:
            return False
        sections.append((start, start + size, align))
    normalized = bytearray(actual)
    previous_end = None
    for start, end, align in sorted(sections):
        if previous_end is not None:
            gap = start - previous_end
            if gap < 0:
                return False
            if (gap and align > 1 and align & (align - 1) == 0
                    and gap == (-(vma + previous_end)) % align
                    and expected[previous_end:start] == bytes(gap)
                    and actual[previous_end:start] == b"\xff" * gap):
                normalized[previous_end:start] = expected[previous_end:start]
        previous_end = end
    return normalized == expected


def verify_image(path, inferior, address, size):
    """Compare immutable load segments to target bytes before trusting DWARF addresses."""
    digest = hashlib.sha256()
    executable = False
    writable = False
    with path.open("rb") as stream:
        header = stream.read(52)
        if (len(header) != 52 or header[:6] != b"\x7fELF\x01\x01"
                or struct.unpack_from("<HH", header, 16) != (2, 40)):
            fail("expected a 32-bit little-endian ARM executable")
        offset, = struct.unpack_from("<I", header, 28)
        stride, count = struct.unpack_from("<HH", header, 42)
        if stride != 32 or not count:
            fail("invalid ELF program headers")
        stream.seek(offset)
        table = stream.read(stride * count)
        if len(table) != stride * count:
            fail("truncated ELF program headers")
        for kind, file_offset, vma, _, length, mem_size, flags, _ in struct.iter_unpack("<8I", table):
            if kind != 1:
                continue
            in_ram = RAM_START <= vma <= vma + mem_size <= RAM_END
            in_flash = FLASH_START <= vma <= vma + mem_size <= FLASH_END
            if length > mem_size or not (in_ram or (in_flash and not flags & 2)):
                fail("load segment outside supported SRAM or read-only STM32F407 flash")
            if flags & 2:
                writable |= vma <= address and address + size <= vma + mem_size
            elif length:
                stream.seek(file_offset)
                expected = stream.read(length)
                if len(expected) != length:
                    fail("truncated immutable load segment")
                actual = bytes(inferior.read_memory(vma, length))
                if actual != expected:
                    if not in_flash or not matches_with_erased_padding(stream, header, vma, file_offset, expected, actual):
                        fail("immutable target bytes differ from the selected ELF at %#x" % vma)
                executable |= bool(flags & 1)
        if not (executable and writable):
            fail("ELF has no verified executable segment or writable RTOS descriptor")
        stream.seek(0)
        for block in iter(lambda: stream.read(65536), b""):
            digest.update(block)
    return digest.hexdigest()


def word(root, name):
    value = root[name]
    if value.type.strip_typedefs().code != gdb.TYPE_CODE_INT or value.type.sizeof != 4:
        fail("invalid ABI field " + name)
    return int(value) & 0xFFFFFFFF


def array(root, name, size):
    value = root[name]
    dtype = value.type.strip_typedefs()
    if dtype.code != gdb.TYPE_CODE_ARRAY or dtype.range() != (0, size - 1):
        fail("invalid ABI array " + name)
    return value


def state(root, prefix):
    tasks = []
    resources = []
    task_rows = array(root, prefix + "tasks", TASK_CAPACITY)
    resource_rows = array(root, prefix + "resources", TASK_CAPACITY)
    for index in range(TASK_CAPACITY):
        task = task_rows[index]
        if word(task, "id"):
            row = {field: word(task, field) for field in TASK_FIELDS}
            row["state"] = STATES.get(row["state"], "UNKNOWN")
            tasks.append(row)
        resource = resource_rows[index]
        if word(resource, "id"):
            resources.append({"id": word(resource, "id"), "owner": word(resource, "owner")})
    isrs = array(root, prefix + "isrs", 8)
    depth = word(root, prefix + "isr_depth")
    if depth > 8:
        fail("invalid ISR nesting depth")
    return {"tick": word(root, prefix + "tick"), "current": word(root, prefix + "current"),
            "tasks": tasks, "resources": resources, "critical_depth": word(root, prefix + "critical_depth"),
            "isr_stack": [int(isrs[i]) for i in range(depth)]}


def stopped_target():
    inferior = gdb.selected_inferior()
    threads = inferior.threads()
    if not threads or not all(thread.is_stopped() for thread in threads):
        fail("halt the target before reading diagnostics")
    matches = [sym for sym in gdb.lookup_static_symbols("LUCH_RTOS")
               if sym.symtab and sym.symtab.filename.replace("\\", "/").split("/")[-1] == "rtos_debug.luch"]
    if len(matches) != 1:
        fail("no unique LUCH_RTOS descriptor; import rtos_debug.luch and build with -g")
    root = matches[0].value()
    address, size = int(root.address), int(root.type.sizeof)
    if size < 4 or size > 65536 or not RAM_START <= address <= RAM_END - size or address % 4:
        fail("descriptor is outside supported SRAM")
    path = gdb.current_progspace().filename
    if not path:
        fail("load symbols from the matching ELF")
    objfile = matches[0].symtab.objfile
    symbol_image = objfile.owner or objfile
    if Path(symbol_image.filename).resolve() != Path(path).resolve():
        fail("RTOS descriptor symbols belong to a different ELF")
    digest = verify_image(Path(path), inferior, address, size)
    root.fetch_lazy()
    if word(root, "magic") != MAGIC or word(root, "version") != 1:
        fail("unsupported or uninitialized LUCH_RTOS descriptor")
    return inferior, root, digest


def capture(root, digest):
    if word(root, "busy"):
        fail("recorder update in progress; snapshot is unknown at this instruction")
    head, count = word(root, "head"), word(root, "count")
    if head >= TRACE_CAPACITY or count > TRACE_CAPACITY:
        fail("invalid ring bounds")
    entries = array(root, "events", TRACE_CAPACITY)
    events = []
    for index in range(count):
        item = entries[(head - count + index) % TRACE_CAPACITY]
        event = {field: word(item, field) for field in EVENT_FIELDS}
        code = event["kind"]
        event["kind"] = EVENTS[code] if 0 < code < len(EVENTS) else "UNKNOWN"
        events.append(event)
    if events and ((events[-1]["seq"] + 1) & 0xFFFFFFFF) != word(root, "next_seq"):
        fail("ring tail and published sequence disagree; trace is unknown")
    valid = word(root, "state_valid") == 1
    lost = word(root, "lost")
    baseline = state(root, "base_") if valid and not lost and events else None
    return {"version": 1, "build_id": word(root, "build_id"), "elf_sha256": digest,
            "clock_hz": word(root, "clock_hz"), "clock_domain": word(root, "clock_domain"),
            "lost": lost, "next_seq": word(root, "next_seq"),
            "enabled": word(root, "enabled"), "frozen": word(root, "frozen"), "events": events,
            "snapshot": state(root, "") if valid else None, "baseline": baseline}


def registers():
    frame = gdb.newest_frame()
    names = [f"r{i}" for i in range(13)] + ["sp", "lr", "pc", "xpsr", "msp", "psp", "control", "basepri", "primask"]
    values = {}
    for name in names:
        try:
            values[name] = int(frame.read_register(name)) & 0xffffffff
        except (ValueError, gdb.error):
            continue
    return values


def source_position(pc):
    line = gdb.find_pc_line(pc & ~1)
    if line.symtab:
        return {"source": line.symtab.filename, "line": line.line}
    return {}


def task_context(inferior, snapshot, task):
    if task["id"] == snapshot["current"]:
        regs = registers()
        if snapshot["isr_stack"] or regs.get("xpsr", 0) & 511:
            fail("CPU is executing an exception; interrupted task registers are unavailable")
    else:
        if task["context_format"] != 1:
            fail("no supported saved context for this task")
        sp, low, high = (task[key] for key in ("saved_sp", "stack_low", "stack_high"))
        if sp % 4 or not RAM_START <= low <= sp <= sp + 68 <= high <= RAM_END:
            fail("invalid saved stack bounds")
        words = struct.unpack("<17I", inferior.read_memory(sp, 68))
        if words[8] != 0xfffffffd:
            fail("only a basic PSP exception frame is supported")
        regs = dict(zip([f"r{i}" for i in range(4, 12)], words[:8]))
        regs.update(zip(("r0", "r1", "r2", "r3", "r12", "lr", "pc", "xpsr"), words[9:]))
        regs["sp"] = sp + 68 + (4 if regs["xpsr"] & 512 else 0)
        if regs["sp"] > high or not regs["xpsr"] & (1 << 24) or regs["xpsr"] & 511:
            fail("invalid hardware frame for a saved Thread-mode task")
    return {"task": task["id"], "registers": regs, **source_position(regs["pc"])}


def dump_capture(data, filename):
    payload = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    if filename is None:
        gdb.write(payload)
        return
    result = Path(filename).resolve()
    if result == Path(gdb.current_progspace().filename).resolve():
        fail("dump destination is the active ELF")
    temporary = None
    try:
        with tempfile.NamedTemporaryFile("w", dir=result.parent, encoding="utf-8", delete=False) as stream:
            temporary = Path(stream.name)
            stream.write(payload)
        os.replace(temporary, result)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)
    gdb.write(f"Wrote {result}\n")


def crash_state(inferior, data):
    """Capture only readable Cortex-M registers and bounded SRAM stack prefixes."""
    regs = registers()
    fault_status = {}
    # Cortex-M4 SCB. The fault address registers have independent validity bits.
    for name, address in (("icsr", 0xE000ED04), ("shcsr", 0xE000ED24),
                          ("cfsr", 0xE000ED28), ("hfsr", 0xE000ED2C),
                          ("mmfar", 0xE000ED34), ("bfar", 0xE000ED38)):
        cfsr = fault_status.get("cfsr", 0)
        if (name == "mmfar" and not cfsr & (1 << 7)) or (name == "bfar" and not cfsr & (1 << 15)):
            continue
        try:
            fault_status[name] = int.from_bytes(inferior.read_memory(address, 4), "little")
        except gdb.MemoryError:
            continue
    stacks = []

    def save_stack(owner, pointer, low, high):
        if RAM_START <= low <= pointer < high <= RAM_END:
            size = min(256, high - pointer)
            stacks.append({"owner": owner, "address": pointer,
                           "bytes": bytes(inferior.read_memory(pointer, size)).hex()})

    state_at_stop = data.get("snapshot") or {}
    current = state_at_stop.get("current", 0)
    active_range = (RAM_START, RAM_END)
    for task in state_at_stop.get("tasks", []):
        low, high = task["stack_low"], task["stack_high"]
        if task["id"] == current and low < high and not regs.get("xpsr", 0) & 511:
            active_range = low, high
        elif task["id"] != current:
            save_stack(task["id"], task["saved_sp"], low, high)
    save_stack("cpu", regs.get("sp", 0), *active_range)
    return {"registers": regs, "fault_status": fault_status, "stacks": stacks,
            **source_position(regs.get("pc", 0))}


def unsigned_arg(value):
    number = int(value, 0)
    if not 0 <= number < 2**32:
        fail("expected an unsigned 32-bit integer")
    return number


def analysis_options(data, arguments):
    """Allow timing budgets in the guest clock domain without baking in a policy."""
    for arg in arguments:
        key, _, value = arg.partition("=")
        if key == "ready":
            data["ready_threshold"] = unsigned_arg(value)
        elif key == "period" and ":" in value:
            task, ticks = value.split(":", 1)
            data.setdefault("periods", {})[str(unsigned_arg(task))] = unsigned_arg(ticks)
        elif key == "policy" and value == "fixed-priority-preemptive":
            data["scheduler_policy"] = value
        else:
            fail("expected ready=TICKS, period=TASK:TICKS or policy=fixed-priority-preemptive")


class RtosCommand(gdb.Command):
    """Inspect Luch RTOS tasks and telemetry while the processor is halted.

rtos snapshot | tasks | resources | context TASK
rtos trace start | stop | dump [FILE]
rtos state SEQ | timeline | stats | diagnose
    stats/diagnose accept ready=TICKS, period=TASK:TICKS and policy=fixed-priority-preemptive
rtos crash FILE  -- store a stopped-state capture, CPU registers and stack prefixes
"""

    def __init__(self, directory):
        super().__init__("rtos", gdb.COMMAND_DATA)
        self.analysis_path = directory / "luch_rtos_analysis.py"
        self.engine = None

    def analysis(self, data, at_seq=None):
        if self.engine is None:
            spec = importlib.util.spec_from_file_location("luch_rtos_analysis", self.analysis_path)
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)
            self.engine = module
        return self.engine.analyze(data, at_seq=at_seq)

    def invoke(self, argument, from_tty):
        self.dont_repeat()
        try:
            self.execute(gdb.string_to_argv(argument))
        except (OSError, ValueError, gdb.error) as error:
            raise gdb.GdbError(str(error)) from None

    def execute(self, args):
        if not args or args == ["help"]:
            gdb.write(self.__doc__ + "\n")
            return
        inferior, root, digest = stopped_target()
        if args in (["trace", "start"], ["trace", "stop"]):
            if word(root, "busy"):
                fail("recorder update in progress; wait for a stable stop")
            if word(root, "frozen"):
                fail("flight recorder is frozen")
            enabled = root["enabled"]
            status = word(root, "enabled")
            if status > 2:
                fail("invalid recorder control word")
            if args[1] == "start" and word(root, "state_valid") != 1:
                fail("cannot checkpoint an unknown scheduler state")
            if args[1] == "start" and status in (1, 2):
                gdb.write("Recording is active or already requested.\n")
                return
            start = args[1] == "start"
            inferior.write_memory(int(enabled.address), struct.pack("<I", 2 if start else 0))
            gdb.write("Start requested; next kernel hook opens a new checkpoint.\n" if start else "Recording stopped.\n")
            return
        if args[0] == "crash" and len(args) == 2:
            try:
                data = capture(root, digest)
            except (gdb.GdbError, gdb.error) as error:
                data = {"version": 1, "elf_sha256": digest, "build_id": word(root, "build_id"),
                        "snapshot": None, "baseline": None, "events": [], "lost": 0,
                        "clock_hz": word(root, "clock_hz"), "clock_domain": word(root, "clock_domain"),
                        "reason": str(error)}
            data["halt"] = crash_state(inferior, data)
            dump_capture(data, args[1])
            return
        data = capture(root, digest)
        if args[:2] == ["trace", "dump"] and len(args) in (2, 3):
            dump_capture(data, args[2] if len(args) == 3 else None)
            return
        if args[0] == "state" and len(args) == 2:
            replay = self.analysis(data, at_seq=unsigned_arg(args[1]))
            output = {"history_known": replay["history_known"], "state": replay["state"]}
        elif args[0] in ("stats", "diagnose", "timeline"):
            analysis_options(data, args[1:])
            key = "diagnostics" if args[0] == "diagnose" else args[0]
            replay = self.analysis(data)
            output = replay[key]
            if key == "stats":
                output = dict(output, history_known=replay["history_known"])
        elif args in (["snapshot"], ["tasks"], ["resources"]) or args[0] == "context" and len(args) == 2:
            snapshot = data["snapshot"]
            if snapshot is None:
                fail("kernel marked its task/resource snapshot unknown")
            if args[0] in ("snapshot", "tasks"):
                try:
                    enum = gdb.lookup_type("enum LuchRtosTaskName")
                except gdb.error:
                    enum = None
                if enum is not None and enum.code == gdb.TYPE_CODE_ENUM:
                    names = {field.enumval: field.name for field in enum.fields()}
                    for task in snapshot["tasks"]:
                        if task["id"] in names:
                            task["name"] = names[task["id"]]
            if args[0] == "snapshot":
                output = snapshot
            elif args[0] == "context":
                task_id = unsigned_arg(args[1])
                task = next((row for row in snapshot["tasks"] if row["id"] == task_id), None)
                if task is None:
                    fail("unknown task ID")
                output = task_context(inferior, snapshot, task)
            else:
                output = snapshot[args[0]]
        elif args == ["trace"]:
            output = {key: data[key] for key in ("enabled", "frozen", "lost", "next_seq", "clock_hz", "clock_domain")}
        else:
            fail("unknown command or arguments; see help rtos")
        gdb.write(json.dumps(output, ensure_ascii=False, indent=2) + "\n")


# GDB can source the script both through a launch configuration and manually.
if not hasattr(gdb, "_luch_rtos_command"):
    gdb._luch_rtos_command = RtosCommand(Path(__file__).resolve().parent)
