/* Deliberately fault task 2. Mode is set at fault_test_start by the QEMU tests. */
.syntax unified
.cpu cortex-m4
.thumb
.fpu fpv4-sp-d16
.section .bss.fault_test,"aw",%nobits
.balign 32
test_denied_word: .space 32
test_descriptor: .space 40
test_scratch: .space 128
test_scratch_top:
test_finished: .space 4

.section .text.fault_test,"ax",%progbits
.global luch_rtos_descriptor, luch_main, luch_rtos_select, luch_rtos_tick, luch_rtos_entry
.thumb_func
luch_rtos_descriptor:
    ldr r0, =test_descriptor
    bx lr
.thumb_func
luch_main:
    ldr r0, =test_descriptor
    movw r1, #16000
    str r1, [r0]
    bx lr
.thumb_func
luch_rtos_select:
    ldr r0, =test_finished
    ldr r0, [r0]
    rsb r0, r0, #2
    bx lr
.thumb_func
luch_rtos_tick:
    bx lr
.thumb_func
luch_rtos_entry:
    movs r0, #0
.global fault_test_start, fault_test_site
.thumb_func
fault_test_start:
    cmp r0, #1
    bne 1f
    ldr r1, =test_scratch_top
    msr psp, r1
1:  cmp r0, #2
    bne 2f
    vmov s0, r0
2:  cmp r0, #3
    bne 3f
    movs r1, #0
    msr control, r1
    isb
3:  cmp r0, #5
    beq test_mpu
    cmp r0, #6
    beq test_bus
    cmp r0, #7
    beq test_mpu
    cmp r0, #4
    bne fault_test_site
    ldr r1, =0xe000ed24
    ldr r2, [r1]
    orr r2, #0x40000
    str r2, [r1]
    dsb
    isb
.thumb_func
fault_test_site:
    udf #0

/* Fixture-only continuation for the Discovery loader after verifying the dump. */
.global fault_test_finished, fault_test_exception_return
.thumb_func
fault_test_finished:
    ldr r0, =test_finished
    movs r1, #1
    str r1, [r0]
    ldr r0, =0xe000ed04
    mov r1, #0x10000000
    str r1, [r0]
4:  b 4b
.thumb_func
fault_test_exception_return:
    msr msp, r0
    bx r1

/* Restrict a 32-byte region to trigger a data access or stacking violation. */
test_mpu:
    ldr r1, =0xe000ed24
    ldr r2, [r1]
    orr r2, #0x10000
    str r2, [r1]
    ldr r1, =0xe000ed94         /* MPU CTRL, RNR, RBAR, RASR */
    movs r2, #0
    str r2, [r1, #4]
    ldr r3, =test_denied_word
    cmp r0, #7
    bne 5f
    mrs r3, psp
    sub r3, #32
    bic r3, #31                 /* RBAR[4:0] are VALID/REGION, not address */
5:  str r3, [r1, #8]
    movs r2, #9                /* enabled, 32 bytes, no access */
    str r2, [r1, #12]
    movs r2, #5                /* enable MPU and privileged default map */
    str r2, [r1]
    dsb
    isb
    cmp r0, #7
    beq fault_test_site
    b fault_test_access
test_bus:
    ldr r1, =0xe000ed24
    ldr r2, [r1]
    orr r2, #0x20000
    str r2, [r1]
    ldr r3, =0xe000ed00         /* unprivileged PPB access */
    mrs r2, control
    orr r2, #1
    msr control, r2
    isb
.global fault_test_access
.thumb_func
fault_test_access:
    ldr r2, [r3]
    b .
