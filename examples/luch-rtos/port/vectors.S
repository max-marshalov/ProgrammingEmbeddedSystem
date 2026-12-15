/* Cortex-M4 exceptions and board-specific STM32F4 external IRQ slots. */
.syntax unified
.cpu cortex-m4
.thumb
.section .text.rtos_default,"ax",%progbits
.thumb_func
rtos_default:
    b.w __luch_default_handler

/* Preserve the hardware's stack pointers before any compiler prologue. */
.thumb_func
rtos_capture_fault:
    cpsid f
    mov r0, lr
    mrs r1, msp
    mrs r2, psp
    mrs r3, ipsr
    ldr r12, =fault_stack_top
    msr msp, r12
    isb
    bl rtos_record_fault
.global rtos_fault_park
.thumb_func
rtos_fault_park:
    b rtos_fault_park

.section .bss.fault_stack,"aw",%nobits
.balign 8
.space 512
fault_stack_top:

.macro external index
    .weak __luch_irq_\index
    .thumb_set __luch_irq_\index, rtos_default
    .word __luch_irq_\index
.endm

.section .isr_vector,"a",%progbits
.balign 512
.word _estack, Reset_Handler
.word rtos_default              /* NMI */
.rept 4
    .word rtos_capture_fault    /* HardFault, MemManage, BusFault, UsageFault */
.endr
.word 0, 0, 0, 0
.word rtos_svc, rtos_default, 0, rtos_pendsv, __luch_irq_15
.irp n,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36,37,38,39,40,41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76
    external \n
.endr
#if defined(RTOS_F405)
.word 0, 0
#else
external 77
external 78
#endif
.irp n,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93
    external \n
.endr
#if defined(RTOS_F405)
.word 0
#else
external 94
#endif
.word 0
external 96
external 97
#if defined(RTOS_F427)
.irp n,98,99,100,101,102,103
    external \n
.endr
.word 0, 0
external 106
#endif
