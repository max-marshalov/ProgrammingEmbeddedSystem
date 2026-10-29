/*
 * startup.c — точка входа standalone-образа.
 *
 * Порядок:
 *   1. SP из таблицы векторов.
 *   2. .data из flash/образа, .bss в ноль.
 *   3. VTOR на нашу таблицу (для RAM-профиля это обязательно).
 *   4. FPU CP10/CP11 — ABI hard-float, даже если язык пока без float.
 *   5. clock_init() — выбранный вариант тактирования.
 *   6. board_init() — DWT и SysTick уже на фактической частоте.
 *   7. main().
 */

#include <stdint.h>

#include "board.h"
#include "clock.h"

extern uint32_t __vector_table;
extern uint32_t _estack;
extern uint32_t _sidata;
extern uint32_t _sdata;
extern uint32_t _edata;
extern uint32_t _sbss;
extern uint32_t _ebss;

extern int main(void);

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

void Reset_Handler(void)
{
    uint32_t *src;
    uint32_t *dst;

    __asm__ volatile("mov sp, %0" ::"r"(&_estack) : "memory");

    src = &_sidata;
    for (dst = &_sdata; dst < &_edata;) {
        *dst++ = *src++;
    }
    for (dst = &_sbss; dst < &_ebss;) {
        *dst++ = 0u;
    }

    SCB_VTOR = (uint32_t)&__vector_table;
    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");

    /* CP10/CP11: полный доступ к FPU. Без этого первая же
     * VFP-инструкция даст UsageFault, хотя ABI обещает hard-float. */
    SCB_CPACR |= (0xFu << 20);
    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");

    clock_init();
    board_init();

    (void)main();

    for (;;) {
    }
}
