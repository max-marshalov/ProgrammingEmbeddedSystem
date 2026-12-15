/* Machine-register fixture for the port. Tasks never yield: only SysTick may
 * preempt them. Each uses 32 distinct FP register words and eight integer
 * callee-saved registers, and checks its own PSP locals on every iteration. */
.syntax unified
.cpu cortex-m4
.thumb
.fpu fpv4-sp-d16
.section .bss.port_test,"aw",%nobits
.balign 8
test_descriptor: .space 40
test_current: .space 4
test_passes: .space 16
.section .text.port_test,"ax",%progbits
.global luch_rtos_descriptor
.thumb_func
luch_rtos_descriptor:
    ldr r0, =test_descriptor
    bx lr
.global luch_main
.thumb_func
luch_main:
    ldr r0, =test_descriptor
    ldr r1, =4096
    str r1, [r0]
    bx lr
.global luch_rtos_select
.thumb_func
luch_rtos_select:
    ldr r1, =test_current
    ldr r0, [r1]
    cmp r0, #2
    ite eq
    moveq r0, #3
    movne r0, #2
    str r0, [r1]
    bx lr
.global luch_rtos_tick
.thumb_func
luch_rtos_tick:
    mrs r0, ipsr
    cmp r0, #15
    bne rtos_test_fail
    ldr r0, =0xe000ed04
    mov r1, #0x10000000
    str r1, [r0]
    bx lr
.global luch_rtos_entry
.thumb_func
luch_rtos_entry:
    sub sp, #264
    str r0, [sp, #256]          /* ID and expected values belong to this task */
    mov r1, sp
    lsls r2, r0, #8
    add r3, r1, #128
1:  str r2, [r1], #4
    adds r2, #1
    cmp r1, r3
    blo 1b
    mov r1, sp
    vldmia r1, {s0-s31}
    adds r4, r0, #4
    adds r5, r0, #5
    adds r6, r0, #6
    adds r7, r0, #7
    add r8, r0, #8
    add r9, r0, #9
    add r10, r0, #10
    add r11, r0, #11
2:  mrs r0, control
    tst r0, #2
    beq rtos_test_fail
    ldr r0, [sp, #256]
    .irp reg,4,5,6,7,8,9,10,11
        add r1, r0, #\reg
        cmp r\reg, r1
        bne rtos_test_fail
    .endr
    mov r1, sp
    add r2, sp, #128
    vstmia r2, {s0-s31}
3:  ldr r3, [r1], #4
    ldr r12, [r2], #4
    cmp r3, r12
    bne rtos_test_fail
    add r3, sp, #128
    cmp r1, r3
    blo 3b
    ldr r1, =test_passes
    ldr r2, [r1,r0,lsl #2]
    adds r2, #1
    str r2, [r1,r0,lsl #2]
    ldr r2, =test_descriptor
    ldr r2, [r2,#8]
    cmp r2,#12
    blo 2b
    ldr r2, [r1,#8]
    cbz r2, test_retry
    ldr r2, [r1,#12]
    cbz r2, test_retry
.global rtos_test_pass
.thumb_func
rtos_test_pass:
    b rtos_test_pass
test_retry:
    b 2b
.global rtos_test_fail
.thumb_func
rtos_test_fail:
    b rtos_test_fail
