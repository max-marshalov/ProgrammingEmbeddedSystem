set pagination off
set confirm off
set breakpoint pending off
target extended-remote 127.0.0.1:3333
set $sp = 0x20020000
set $pc = Reset_Handler
break main.luch:71
continue
python
def value(name):
    return int(gdb.parse_and_eval(name))
def at(line):
    assert gdb.selected_frame().find_sal().line == line, str(gdb.selected_frame().find_sal())
at(71)
assert value("debug_ticks") == 1 and value("leds") == 0x1000
end
next
python
at(72)
assert value("*(unsigned int*)0x40020C14") & 0xF000 == 0x1000
end
continue
python
at(71)
assert value("debug_ticks") == 2 and value("debug_value") == 3
assert value("counter") == 1 and value("leds") == 0x2000
end
next
python
at(72)
assert value("*(unsigned int*)0x40020C14") & 0xF000 == 0x2000
end
echo Physical F407 SysTick and GPIOD checks passed.\n
delete breakpoints
monitor resume
set $odr_before = *(unsigned int*)0x40020C14
shell sleep 1
set $odr_after = *(unsigned int*)0x40020C14
python assert int(gdb.parse_and_eval("$odr_before")) != int(gdb.parse_and_eval("$odr_after"))
echo Free-run GPIOD change passed.\n
disconnect
quit
