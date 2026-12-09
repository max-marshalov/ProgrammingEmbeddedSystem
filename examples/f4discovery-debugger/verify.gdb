set pagination off
set confirm off
set breakpoint pending off
set backtrace past-main on
set backtrace past-entry on
python
def at(filename, line):
    sal = gdb.selected_frame().find_sal()
    assert sal.symtab is not None, "missing source location"
    assert sal.symtab.filename.replace("\\", "/").split("/")[-1] == filename, str(sal)
    assert sal.line == line, str(sal)
def value(name):
    return int(gdb.parse_and_eval(name))
end
break main.luch:67
continue
python at("main.luch", 67)
python assert value("counter") == 0 and value("debug_ticks") == 0
step
python at("main.luch", 42)
break main.luch:46
continue
python at("main.luch", 46)
python assert value("value") == 0 and value("count") == 0
python assert value("signed_value") == -4 and value("enabled") == 1
python assert float(gdb.parse_and_eval("fraction")) == 1.5
python assert value("debug_ticks") == 0 and value("debug_value") == 0
python assert value("debug_enabled") == 1
backtrace
up
python at("main.luch", 67)
python assert value("counter") == 0
up
python
reset = gdb.selected_frame()
assert reset is not None and reset.name() == "Reset_Handler"
assert reset.older() is None and reset.unwind_stop_reason() == gdb.FRAME_UNWIND_OUTERMOST
end
down
next
python at("main.luch", 47)
python assert value("enabled") == 0
next
python at("main.luch", 48)
python assert value("count") == 0 and value("debug_enabled") == 0
next
python at("main.luch", 49)
python assert value("count") == 2
finish
python at("main.luch", 67)
next
python at("main.luch", 68)
python assert value("result") == 2
next
python at("main.luch", 69)
python assert value("debug_value") == 2
next
python at("main.luch", 70)
python assert value("debug_ticks") == 1
break main.luch:71
continue
python at("main.luch", 71)
python assert value("leds") == 0x1000
break record_sample
continue
python assert value("tick") == 1 and value("result") == 2
finish
python assert value("debug_trace.samples[0]") == 2 and value("debug_trace.slot") == 0
echo Luch STM32F4Discovery GDB checks passed.\n
disconnect
quit
