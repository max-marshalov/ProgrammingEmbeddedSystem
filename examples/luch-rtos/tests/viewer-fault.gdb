# Run against a freshly loaded, initialized Discovery viewer. $mode is 1 or 2.
set pagination off
python
mode = int(gdb.parse_and_eval("$mode"))
assert mode in (1, 2)
req = int(gdb.parse_and_eval("(unsigned)&'luch.static.fault_request'"))
assert 0x20000000 <= req <= 0x2001fffc
gdb.selected_inferior().write_memory(req, mode.to_bytes(4,"little"))
end
tbreak *rtos_fault_park
continue
python
f = gdb.parse_and_eval("rtos_fault")
print(gdb.execute("p/x rtos_fault", to_string=True).strip())
pc = int(f["pc"])
print(gdb.execute("x/i "+hex(pc),to_string=True).strip())
assert int(f["magic"]) == 0x4c464c54 and int(f["version"]) == 1
assert int(f["exception"]) == (6 if mode == 1 else 3)
assert int(f["task_id"]) == 8 and int(f["frame_valid"]) == 1
assert int(f["cfsr"]) == 1 << 16 and int(f["hfsr"]) == (0 if mode == 1 else 1 << 30)
assert int.from_bytes(gdb.selected_inferior().read_memory(pc,2),"little") >> 8 == 0xde
assert int(gdb.parse_and_eval("area.ctl.life")) == 2
assert "fault_control" in gdb.execute("info symbol "+hex(pc),to_string=True)
print("PASS", "UsageFault" if mode == 1 else "HardFault")
end
