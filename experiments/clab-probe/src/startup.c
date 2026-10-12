/*
 * startup.c — точка входа образа и таблица векторов.
 *
 * Этот файл заменяет весь HAL + SystemInit + __libc_init_array
 * из эталонного проекта SDK_cLAB.
 *
 * Порядок инициализации обязателен:
 *   1. SP — из таблицы векторов. Загрузчик cLab это уже сделал,
 *      но образ может быть запущен и напрямую через Reset_Handler.
 *   2. Копирование .data и обнуление .bss — до первого обращения
 *      к любой глобальной переменной.
 *   3. Установка VTOR. Для образа в ОЗУ это обязательно: после сброса
 *      VTOR указывает на 0x00000000, что на F407 алиасится во флеш,
 *      и ни SysTick, ни внешние прерывания не работают (H2).
 *   4. Только после этого включаются DWT и SysTick.
 */

#include <stdint.h>

#include "board.h"

/* Символы из скрипта линковки */
extern uint32_t __vector_table;
extern uint32_t _estack;
extern uint32_t _sidata;
extern uint32_t _sdata;
extern uint32_t _edata;
extern uint32_t _sbss;
extern uint32_t _ebss;

extern int main(void);

/* Тела обработчиков — в handlers.c */
void Default_Handler(void);
void NMI_Handler(void);
void HardFault_Handler(void);
void MemManage_Handler(void);
void BusFault_Handler(void);
void UsageFault_Handler(void);
void SVC_Handler(void);
void DebugMon_Handler(void);
void PendSV_Handler(void);
void SysTick_Handler(void);

void Reset_Handler(void);

/*
 * Таблица векторов — в startup_vectors.S. Здесь только то,
 * что из неё нужно: адрес для установки VTOR.
 */
extern uint32_t g_vector_table;

void Reset_Handler(void)
{
    uint32_t *src;
    uint32_t *dst;

    /* --- 1. Стек --- */
    __asm__ volatile("mov sp, %0" ::"r"(&_estack) : "memory");

    /* --- 2. Инициализация памяти ---
     * В профиле clab _sidata == _sdata, и цикл копирования не делает
     * ничего: .bin уже содержит .data по нужному адресу.
     * В профиле flash цикл копирует данные из флеша в ОЗУ. */
    src = &_sidata;
    for (dst = &_sdata; dst < &_edata;) {
        *dst++ = *src++;
    }
    for (dst = &_sbss; dst < &_ebss;) {
        *dst++ = 0u;
    }

    /* --- 3. Таблица векторов ---
     * dsb/isb обязательны: без них процессор может продолжить
     * выполнение со старым значением VTOR из конвейера. */
    SCB_VTOR = (uint32_t)&g_vector_table;
    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");

    /* --- 4. Периферия --- */
    board_init();

    (void)main();

    /* main не возвращается: он завершает трассу через SDK_TRACE_Stop.
     * Если всё же вернулся — висяк, чтобы не уйти в мусор. */
    for (;;) {
    }
}