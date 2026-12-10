set pagination off
set backtrace past-main on
maintenance packet qqemu.sstepbits
maintenance packet qqemu.sstep
break compiler/examples/isr/main.luch:9
break compiler/examples/isr/main.luch:16
continue
info threads
bt
python
assert gdb.selected_frame().name() == "tick"
assert (int(gdb.parse_and_eval("$xpsr")) & 511) == 15
assert len(gdb.selected_inferior().threads()) == 1
assert int(gdb.parse_and_eval("COUNT")) == 0
frame = gdb.selected_frame()
while frame is not None and frame.name() != "main":
    frame = frame.older()
assert frame is not None
registers = {reg.name.lower() for reg in gdb.selected_frame().architecture().registers()}
print("GDB named registers at this stop: " +
      ", ".join(name + ("=yes" if name in registers else "=no")
                for name in ("sp", "xpsr", "msp", "psp", "control", "basepri", "primask")))
end
print COUNT
continue
python assert gdb.selected_frame().name() == "main"
python assert (int(gdb.parse_and_eval("$xpsr")) & 511) == 0
python assert int(gdb.parse_and_eval("COUNT")) == 1
print COUNT
disconnect
