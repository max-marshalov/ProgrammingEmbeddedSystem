/* Таблица F427: 16 системных исключений и 82 внешних вектора. */
.syntax unified
.cpu cortex-m4
.thumb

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
    .word Default_Handler /* SysTick */
    .rept 82
    .word Default_Handler
    .endr
.size g_vector_table, . - g_vector_table
