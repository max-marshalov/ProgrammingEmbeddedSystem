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
break calc.luch:18
continue
python at("calc.luch", 18)
python assert value("arg") == 3
step
python at("calc.luch", 4)
break calc.luch:8
continue
python at("calc.luch", 8)
python assert value("signed_value") == -4 and value("enabled") == 1
python assert float(gdb.parse_and_eval("fraction")) == 1.5 and value("count") == 3
python assert value("value") == 3 and value("observed") == 1
backtrace
up
python at("calc.luch", 18)
python assert value("arg") == 3
up
python at("main.luch", 5)
python assert value("seed") == 3
python
reset = gdb.selected_frame().older()
assert reset is not None and reset.name() == "Reset_Handler"
assert reset.older() is None and reset.unwind_stop_reason() == gdb.FRAME_UNWIND_OUTERMOST, reset.unwind_stop_reason()
end
down 2
next
python at("calc.luch", 10)
python assert value("enabled") == 0 and value("count") == 3
next
python at("calc.luch", 11)
python assert value("count") == 4
next
python at("calc.luch", 13)
python assert value("count") == 3 and value("observed") == 4
next
python at("calc.luch", 14)
python assert value("count") == 5
finish
python assert gdb.selected_frame().find_sal().symtab.filename.endswith("calc.luch")
break calc.luch:19
continue
python at("calc.luch", 19)
python assert value("result") == 5
finish
python assert gdb.selected_frame().find_sal().symtab.filename.endswith("main.luch")
break main.luch:6
continue
python at("main.luch", 6)
python assert value("result") == 5
break main.luch:8
continue
python at("main.luch", 8)
python assert value("*(unsigned int*)0x20018000") == 0
next
python at("main.luch", 9)
python assert value("*(unsigned int*)0x20018000") == 1
echo Luch GDB source-level checks passed.\n
disconnect
