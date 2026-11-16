/* Карты F427/F405 по STM32 CMSIS: значение слота — Thumb-адрес обработчика. */
#if defined(LUCH_STM32F427) == defined(LUCH_STM32F405)
#error "Select exactly one STM32 vector table"
#endif
.syntax unified
.cpu cortex-m4
.thumb

/* Алиас должен ссылаться на определение в этом же объекте: иначе LLVM IAS
 * сворачивает релокацию слабого имени сразу в ссылку на внешний символ. */
.section .text.Default_Handler,"ax",%progbits
.global Default_Handler
.type Default_Handler, %function
.thumb_func
Default_Handler:
    b.w __luch_default_handler
.size Default_Handler, . - Default_Handler

/* Аргумент — индекс таблицы, а не CMSIS IRQn. Сильное определение из
 * пользовательского объектного файла заменяет слабую заглушку при линковке. */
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
#if defined(LUCH_STM32F427)
    irq_slot 77           /* IRQ 61: ETH */
    irq_slot 78           /* IRQ 62: ETH_WKUP */
#else
    .word 0, 0           /* IRQ 61..62: reserved on F405 */
#endif
    .irp n,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93
    irq_slot \n           /* IRQ 63..77 */
    .endr
#if defined(LUCH_STM32F427)
    irq_slot 94           /* IRQ 78: DCMI */
#else
    .word 0               /* IRQ 78: reserved on F405 */
#endif
    .word 0               /* IRQ 79: reserved */
    irq_slot 96           /* IRQ 80: RNG / HASH_RNG */
    irq_slot 97           /* IRQ 81: FPU */
#if defined(LUCH_STM32F427)
    .irp n,98,99,100,101,102,103
    irq_slot \n           /* IRQ 82..87: UART7/8, SPI4/5/6, SAI1 */
    .endr
    .word 0, 0            /* IRQ 88..89: reserved */
    irq_slot 106          /* IRQ 90: DMA2D */
#endif
.size g_vector_table, . - g_vector_table
