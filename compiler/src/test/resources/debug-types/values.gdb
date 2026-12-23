set pagination off
set confirm off
set breakpoint pending off
# At an initializer, value is still the previously visible binding.
break main.luch:@INNER_INIT@
break main.luch:@INNER_VALUE@
break main.luch:@REBIND_INIT@
break main.luch:@REBIND_VALUE@
break main.luch:@OUTER_VALUE@
continue
python
def check_line(line, value):
    assert gdb.selected_frame().find_sal().line == line, gdb.selected_frame().find_sal()
    assert int(gdb.parse_and_eval('value')) == value, gdb.parse_and_eval('value')
check_line(@INNER_INIT@, 7)
assert gdb.selected_frame().name() == 'inspect'
assert int(gdb.selected_frame().read_var('long')) == 31
assert int(gdb.selected_frame().read_var('auto')) == 13
assert 'long = 31' in gdb.execute('info locals', to_string=True)
state = gdb.parse_and_eval('saved')
assert state.type.sizeof == 16
assert [f.bitpos for f in state.type.fields()] == [0, 32, 96]
assert int(state['mode']) == 17 and str(state['mode']) == 'Ready'
assert int(state['data'][1]) == 29
rows = gdb.parse_and_eval('rows')
assert rows.type.sizeof == 8 and int(rows['length']) == 2
assert int(rows['data'][1]['prefix']) == 3
assert int(gdb.parse_and_eval('first').dereference()['data'][0]) == 23
end
continue
python check_line(@INNER_VALUE@, 8)
continue
python check_line(@REBIND_INIT@, 8)
continue
python check_line(@REBIND_VALUE@, 10)
continue
python check_line(@OUTER_VALUE@, 7)
disconnect
