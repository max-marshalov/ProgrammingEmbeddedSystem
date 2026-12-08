/* STM32F407: общие IRQ 0..60, ETH 61..62, DCMI 78, HASH_RNG 80, FPU 81. */
.syntax unified
.cpu cortex-m4
.thumb

.section .text.Default_Handler,"ax",%progbits
.global Default_Handler
.type Default_Handler, %function
.thumb_func
Default_Handler:
    b.w __luch_default_handler
.size Default_Handler, . - Default_Handler

.macro irq_slot index
    .weak __luch_irq_\index
    .thumb_set __luch_irq_\index, Default_Handler
    .word __luch_irq_\index
.endm

.section .isr_vector,"a",%progbits
.global g_vector_table
.type g_vector_table, %object
.balign 512
g_vector_table:
    .word _estack
    .word Reset_Handler
    .word Default_Handler /* NMI */
    .word Default_Handler /* HardFault */
    .word Default_Handler /* MemManage */
    .word Default_Handler /* BusFault */
    .word Default_Handler /* UsageFault */
    .word 0, 0, 0, 0
    .word Default_Handler /* SVC */
    .word Default_Handler /* DebugMon */
    .word 0
    .word Default_Handler /* PendSV */
    irq_slot 15           /* SysTick */
    .irp n,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36,37,38,39,40,41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76
    irq_slot \n           /* IRQ 0..60 */
    .endr
    irq_slot 77           /* IRQ 61: ETH */
    irq_slot 78           /* IRQ 62: ETH_WKUP */
    .irp n,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93
    irq_slot \n           /* IRQ 63..77 */
    .endr
    irq_slot 94           /* IRQ 78: DCMI */
    .word 0               /* IRQ 79: reserved */
    irq_slot 96           /* IRQ 80: HASH_RNG */
    irq_slot 97           /* IRQ 81: FPU */
.size g_vector_table, . - g_vector_table
