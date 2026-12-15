/* Plant different patterns in two Thread contexts. No calls between loading
 * and comparing: even caller-saved FP registers must survive preemption. */
.syntax unified
.thumb
.cpu cortex-m4
.fpu fpv4-sp-d16
.global probe_registers
.thumb_func
probe_registers:                 /* seed, &started, &release */
    push {r4-r11,lr}
    vpush {s16-s31}
    sub sp,#260
    str r0,[sp,#256]
    mov r3,sp
    add r12,sp,#128
1:  str r0,[r3],#4
    adds r0,#1
    cmp r3,r12
    bne 1b
    mov r3,sp
    vldmia r3,{s0-s31}
    .irp n,4,5,6,7,8,9,10,11
        add r\n,r0,#\n
    .endr
    movs r3,#1
    str r3,[r1]
    ldr r1,=0xe0001004
    ldr r3,[r1]
2:  ldr r12,[r2]
    cmp r12,#0
    bne 3f
    ldr r12,[r1]
    sub r12,r3
    cmp r12,#0x200000            /* bounded even if partner never signals */
    blo 2b
    b 5f
3:  mrs r1,control
    tst r1,#2
    beq 5f
    ldr r0,[sp,#256]
    adds r0,#32
    .irp n,4,5,6,7,8,9,10,11
        add r1,r0,#\n
        cmp r1,r\n
        bne 5f
    .endr
    mov r0,sp
    add r1,sp,#128
    vstmia r1,{s0-s31}
    add r2,sp,#256
4:  ldr r3,[r0],#4
    ldr r12,[r1],#4
    cmp r3,r12
    bne 5f
    cmp r1,r2
    bne 4b
    movs r0,#1
    b 6f
5:  movs r0,#0
6:  add sp,#260
    vpop {s16-s31}
    pop {r4-r11,pc}
