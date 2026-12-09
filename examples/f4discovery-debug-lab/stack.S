.syntax unified
.thumb
.text
.global run_on_stack
.type run_on_stack, %function
.thumb_func
run_on_stack:
    .cfi_startproc
    push {r4, lr}
    .cfi_def_cfa_offset 8
    .cfi_offset r4, -8
    .cfi_offset lr, -4
    mov r4, sp
    .cfi_def_cfa_register r4
    mov sp, r0
    blx r1
    mov sp, r4
    .cfi_def_cfa_register sp
    pop {r4, pc}
    .cfi_endproc
.size run_on_stack, .-run_on_stack
