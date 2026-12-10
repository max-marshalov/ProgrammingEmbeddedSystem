set pagination off
tbreak *fault_test_start
continue
set $r0 = $mode
tbreak *rtos_fault_park
continue
python
mode = int(gdb.parse_and_eval("$mode"))
f = gdb.parse_and_eval("rtos_fault")
def field(key):
    return int(f[key])
def addr(symbol):
    return int(gdb.parse_and_eval("(unsigned)&" + symbol)) & ~1
assert int(gdb.parse_and_eval("$pc")) == addr("rtos_fault_park"), gdb.selected_frame()
assert field("magic") == 0x4c464c54 and field("version") == 1
print(gdb.execute("p/x rtos_fault", to_string=True))
assert field("task_id") == 2
if mode == 7:
    assert field("cfsr") & (1 << 4) and field("exception") in (3, 4)
else:
    assert field("exception") == {4: 6, 5: 4, 6: 5}.get(mode, 3)
    assert field("cfsr") == {5: 0x82, 6: 0x8200}.get(mode, 0x10000)
    assert field("hfsr") == (0 if mode >= 4 else 1 << 30)
assert int(gdb.parse_and_eval("luch_fault_status")) == field("hfsr")
assert int(gdb.parse_and_eval("luch_program_state")) == 4
assert field("mmfar") == (addr("test_denied_word") if mode == 5 else 0)
assert field("bfar") == (0xe000ed00 if mode == 6 else 0)
assert field("exc_return") == {2: 0xffffffed, 3: 0xfffffff9}.get(mode, 0xfffffffd)
if mode in (1, 7):
    if mode == 1:
        assert field("psp") == addr("test_scratch_top") - 32
    assert field("frame_valid") == field("lr") == field("pc") == field("xpsr") == 0
else:
    site = "fault_test_access" if mode in (5, 6) else "fault_test_site"
    assert field("frame_valid") == 1 and field("pc") == addr(site)
    assert field("lr") == addr("rt_task_return") | 1 and field("xpsr") & (1 << 24)
print("PASS", ["task PSP", "out-of-bounds PSP", "extended FP frame", "thread MSP",
               "UsageFault", "MemManage with MMFAR", "BusFault with BFAR", "stacking fault"][mode])
end
disconnect
