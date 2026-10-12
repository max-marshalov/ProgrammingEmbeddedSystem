/*
 * startup_vectors.S — таблица векторов Cortex-M4.
 *
 * Таблица объявлена в ассемблере, а не в C, по двум причинам.
 *
 * Первая, принципиальная: адрес обработчика в таблице векторов
 * обязан иметь установленный бит Thumb, то есть быть нечётным.
 * В C это выражение ((uintptr_t)Reset_Handler | 1) не является
 * константой времени компиляции, а инициализатор статического
 * массива требует именно константу. В ассемблере это просто .word.
 *
 * Вторая, практическая: эталонный проект SDK_cLAB тоже держит
 * таблицу в .s, поэтому побайтовое сравнение с ним остаётся честным.
 *
 * Слово 0 — начальный SP, слово 1 — адрес сброса. Именно эти два
 * слова читает загрузчик cLab, поэтому таблица идёт первой в .bin.
 * Биты 1 и 2 старшего слова — ICONSUMED/VECTACTIVE, ими владеет
 * процессор, поэтому не трогаются.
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

    /* Исключения процессора */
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

    /* 64 внешних прерывания: IRQ0..IRQ63.
       Ветки CRC, PVD, TAMPER, RTC и FLASH не используются,
       но нули оставлять нельзя — обработчик по умолчанию
       хотя бы гасит признак исключения. */
    .rept 64
    .word Default_Handler
    .endr

.size g_vector_table, . - g_vector_table