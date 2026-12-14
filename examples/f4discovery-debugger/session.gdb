set pagination off
set confirm off
set breakpoint pending off
set backtrace past-main on
set backtrace past-entry on
target extended-remote 127.0.0.1:3333
compare-sections
set $sp = 0x20020000
set $pc = Reset_Handler
break main.luch:46
continue
info args
info locals
backtrace
echo \nStopped in debug_sample. Try: next, print enabled, finish, info locals.\n
