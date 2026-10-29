set pagination off
set confirm off
set architecture armv7e-m
set remotetimeout 20
target extended-remote :3333
monitor reset halt
load
set $sp = *(unsigned int*)0x20000000
set $pc = *(unsigned int*)0x20000004
break hw_park
continue
info registers
dump binary memory /tmp/sdk11m-ccm.bin 0x10000000 0x10008000
detach
quit
