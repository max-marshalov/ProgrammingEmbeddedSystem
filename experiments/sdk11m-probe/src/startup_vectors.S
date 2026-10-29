/*
 * startup_vectors.S — таблица векторов STM32F427.
 *
 * 16 системных исключений + 82 внешних IRQ (F42x/43x).
 * Внешние векторы ведут на Default_Handler: конкретные обработчики
 * появятся вместе с #[isr] в компиляторе.
 */

.syntax unified
.cpu cortex-m4
.thumb

.section .isr_vector,"a",%progbits
.global g_vector_table
.type g_vector_table, %object
.align 2

g_vector_table:
    .word _estack
    .word Reset_Handler

    .word NMI_Handler
    .word HardFault_Handler
    .word MemManage_Handler
    .word BusFault_Handler
    .word UsageFault_Handler
    .word 0
    .word 0
    .word 0
    .word 0
    .word SVC_Handler
    .word DebugMon_Handler
    .word 0
    .word PendSV_Handler
    .word SysTick_Handler

    /* IRQ0..39 — заглушки. */
    .rept 40
    .word Default_Handler
    .endr

    /* IRQ40: EXTI15_10 — кнопка PC15. */
    .word EXTI15_10_IRQHandler

    /* IRQ41..81 — заглушки. */
    .rept 41
    .word Default_Handler
    .endr

.size g_vector_table, . - g_vector_table
