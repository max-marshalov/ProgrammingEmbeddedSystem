/* AAPCS Thumb-2, Cortex-M4F. Task IDs 1..8 index separate 2048-byte PSP stacks.
 * The native port never calls the Luch scheduler with half-published context.
 * Hardware stacks r0-r3,r12,lr,pc,xPSR and, if active, s0-s15 + FPSCR.
 * A task's EXC_RETURN records which hardware frame must be unstacked. */
.syntax unified
.cpu cortex-m4
.thumb
.fpu fpv4-sp-d16
.equ SYSTICK, 0xe000e010
.equ DEMCR,   0xe000edfc
.equ DWT,     0xe0001000
.equ SHPR3,   0xe000ed20
.equ ICSR,    0xe000ed04
.equ PAINT,   0xa5a5a5a5
.section .bss.rtos_port,"aw",%nobits
.balign 8
.global rtos_arena, rtos_arena_end, rtos_id
rtos_arena: .space 8*2048
rtos_arena_end:
rtos_sp: .space 9*4
rtos_id: .space 4
rtos_status: .space 4
rtos_stamp: .space 4

.section .text.rtos_port,"ax",%progbits
.global __wrap_luch_main
.thumb_func
__wrap_luch_main:
#ifdef RTOS_LIVE
    bl rtos_live_init
#endif
    /* A debugger can restart the SRAM image over a live timer. */
    ldr r0, =SYSTICK
    movs r1, #0
    str r1, [r0]
    ldr r0, =0x40000000          /* TIM2_CR1: owned by the SRAM port */
    str r1, [r0]                 /* clock already enabled on a warm restart */
    ldr r0, =ICSR
    ldr r1, =0x0a000000          /* clear pending PendSV and SysTick */
    str r1, [r0]
    dsb
    isb
    bl luch_rtos_descriptor
#if defined(RTOS_F405)
    movs r2, #1                 /* netduinoplus2 timer clock domain */
#elif defined(RTOS_F427)
    movs r2, #2                 /* supports RCC_DCKCFGR.TIMPRE */
#else
    movs r2, #0
#endif
    str r2, [r0, #24]
    ldr r1, =rtos_status
    str r0, [r1]
    ldr r1, =rtos_arena
    str r1, [r0, #12]
    ldr r2, =rtos_arena_end
    ldr r3, =PAINT
1:  str r3, [r1], #4
    cmp r1, r2
    blo 1b

    /* Build all startup frames before starting the scheduler. No allocation
     * or cold-start frame construction is needed from inside PendSV. */
    movs r4, #1
    ldr r5, =rtos_sp
    ldr r6, =rtos_arena
    movs r7, #0
4:  add r1, r6, r4, lsl #11
    sub r1, #68                 /* r4-r11, EXC_RETURN, basic hardware frame */
    str r1, [r5,r4,lsl #2]
    movs r2, #8
5:  str r7, [r1], #4
    subs r2, #1
    bne 5b
    ldr r2, =0xfffffffd
    str r2, [r1], #4
    str r4, [r1]
    str r7, [r1, #4]
    str r7, [r1, #8]
    str r7, [r1, #12]
    str r7, [r1, #16]
    ldr r2, =rt_task_return
    str r2, [r1, #20]
    cmp r4, #1
    ite eq
    ldreq r2, =rt_idle
    ldrne r2, =luch_rtos_entry
    bic r2, #1
    str r2, [r1, #24]
    mov r2, #0x01000000
    str r2, [r1, #28]
    adds r4, #1
    cmp r4, #8
    bls 4b
    ldr r1, =DEMCR
    ldr r2, [r1]
    orr r2, #0x01000000
    str r2, [r1]
    ldr r1, =DWT
    ldr r2, [r1]
    tst r2, #0x02000000
    bne 2f
    orr r2, #1
    str r2, [r1]
    ldr r2, [r1]
    and r2, #1
    str r2, [r0, #20]
2:  bl __real_luch_main
    /* This boot path never returns to the pre-scheduler main stack. */
    cpsie i
    svc #0
    b rt_bad_entry

.global rtos_svc
.thumb_func
rtos_svc:
    cpsid i
    ldr r0, =rtos_id
    ldr r0, [r0]
    cbnz r0, rt_svc_late
    ldr r0, =rtos_status
    ldr r0, [r0]
    ldr r1, [r0]
    cmp r1, #0
    beq rt_bad_entry
    subs r1, #1
    ldr r0, =SYSTICK
    str r1, [r0, #4]
    movs r1, #0
    str r1, [r0, #8]
    ldr r2, =SHPR3
    movs r1, #255
    strb r1, [r2, #2]           /* PendSV is always least urgent */
    movs r1, #128
    strb r1, [r2, #3]
    ldr r2, =rtos_status
    ldr r2, [r2]
    ldr r3, [r2, #28]
    cbz r3, 6f
    ldr r2, =0x40000000         /* start TIM2 next to SysTick, both from zero */
    str r3, [r2]
6:
    movs r1, #7
    str r1, [r0]                /* processor clock, interrupt, enable */
    ldr r0, =_estack
    msr msp, r0                 /* discard first thread's stacked MSP frame */
    b rt_select
rt_svc_late:
    b rt_bad_entry

.global rtos_pendsv
.thumb_func
rtos_pendsv:
    cpsid i
    ldr r1, =DWT+4
    ldr r2, [r1]
    ldr r1, =rtos_stamp
    str r2, [r1]
    ldr r1, =rtos_id
    ldr r1, [r1]
    cbz r1, rt_before_start
    tst lr, #4                  /* task frames must use PSP */
    beq rt_stack_fault
    mrs r0, psp
    /* Verify destination before writing the software frame. Keep bottom guard. */
    ldr r2, =rtos_arena
    subs r3, r1, #1
    add r2, r2, r3, lsl #11
    ldr r3, [r2]
    ldr r12, =PAINT
    cmp r3, r12
    bne rt_stack_fault
    add r3, r2, #(2048-32)       /* highest PSP for basic hardware frame */
    tst lr, #0x10
    it eq
    subeq r3, #72                /* additional hardware FP words */
    cmp r0, r3
    bhi rt_stack_fault
    adds r2, #40
    tst lr, #0x10
    it eq
    addeq r2, #64
    cmp r0, r2
    blo rt_stack_fault
    ldr r2, [r0, #28]            /* stacked xPSR[9]: alignment word above frame */
    tst r2, #0x200
    it ne
    subne r3, #4
    cmp r0, r3
    bhi rt_stack_fault
    tst lr, #0x10
    it eq
    vstmdbeq r0!, {s16-s31}
    stmdb r0!, {r4-r11,lr}
    ldr r2, =rtos_sp
    str r0, [r2, r1, lsl #2]
    b rt_select
rt_before_start:
    cpsie i
    bx lr

rt_select:
    bl luch_rtos_select
    cmp r0, #1
    blo rt_bad_entry
    cmp r0, #8
    bhi rt_bad_entry
    ldr r1, =rtos_id
    ldr r3, [r1]                /* outgoing ID (0 during SVC launch) */
    str r0, [r1]
#ifdef RTOS_LIVE
    push {r0,r3}
    mov r1,r3
    bl rtos_live_switch
    pop {r0,r3}
#endif
    ldr r2, =rtos_sp
    ldr r1, [r2, r0, lsl #2]
    ldr r2, [r1, #32]           /* saved EXC_RETURN after r4-r11 */
    tst r2, #4
    beq rt_stack_fault
    ldmia r1!, {r4-r11,lr}
    tst lr, #0x10
    it eq
    vldmiaeq r1!, {s16-s31}
    msr psp, r1
    cbz r3, 3f
    cmp r3, r0
    beq 3f
    ldr r1, =rtos_status
    ldr r1, [r1]
    ldr r2, [r1, #8]
    adds r2, #1
    str r2, [r1, #8]
    ldr r2, =DWT+4
    ldr r2, [r2]
    ldr r3, =rtos_stamp
    ldr r3, [r3]
    subs r2, r3
    ldr r3, [r1, #4]
    cmp r2, r3
    it hi
    strhi r2, [r1, #4]
3:  isb
    cpsie i
    bx lr

.global __luch_irq_15
.thumb_func
__luch_irq_15:
#ifdef RTOS_LIVE
    push {r4,lr}
    bl luch_rtos_tick
    bl rtos_live_tick
    pop {r4,pc}
#else
    b luch_rtos_tick
#endif
.thumb_func
rt_idle:
    wfi
    b rt_idle
.thumb_func
rt_task_return:
    movs r0, #1
    b rt_panic
rt_stack_fault:
    movs r0, #2
    b rt_panic
rt_bad_entry:
    movs r0, #3
rt_panic:
    cpsid i
#ifdef RTOS_LIVE
    push {r0,lr}
    bl rtos_live_fault
    pop {r0,lr}
#endif
    ldr r1, =rtos_status
    ldr r1, [r1]
    str r0, [r1, #16]
    b __luch_runtime_error

/* Debugger-only handoff from a stopped privileged Thread to the installed
 * STM32 application. Its reset handler initializes its RAM and peripherals. */
.global rtos_resume_flash
.thumb_func
rtos_resume_flash:
    cpsid i
    movs r1, #0
    ldr r0, =SYSTICK
    str r1, [r0]
    ldr r0, =rtos_status
    ldr r0, [r0]
    ldr r3, [r0, #28]
    cbz r3, 7f
    ldr r3, [r0, #36]
    ldr r0, =0x40000000
    str r1, [r0]
#ifndef RTOS_F405
    /* Restore only the TIM2 bits; other peripherals keep their settings. */
    ldr r0, =0x40023840
    ldr r2, [r0]
    bfi r2, r3, #0, #1
    str r2, [r0]
    lsrs r3, #1
    ldr r0, =0x40023860
    ldr r2, [r0]
    bfi r2, r3, #0, #1
    str r2, [r0]
    lsrs r3, #1
    ldr r0, =0xe0042008
    ldr r2, [r0]
    bfi r2, r3, #0, #1
    str r2, [r0]
#endif
7:
    ldr r0, =ICSR
    ldr r2, =0x0a000000
    str r2, [r0]
    msr basepri, r1
    msr faultmask, r1
    msr control, r1
    isb
    ldr r2, =0x08000000
    ldr r0, =0xe000ed08
    str r2, [r0]
    ldr r0, [r2]
    msr msp, r0
    ldr r0, [r2, #4]
    dsb
    isb
    cpsie i
    bx r0
