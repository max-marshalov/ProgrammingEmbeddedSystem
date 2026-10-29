/*
 * clock_hsi16.c — вариант A: остаться на внутреннем HSI 16 МГц.
 *
 * Ни PLL, ни wait states, ни внешнего кварца. Минимум точек отказа,
 * но частота ниже и точность HSI хуже, чем у HSE-кварца.
 */

#include "board.h"
#include "clock.h"

void clock_init(void)
{
    g_clock_fallback = 0u;

    /* Переключиться на HSI и убрать делители. */
    RCC_CFGR = 0u;
    while ((RCC_CFGR & 0xCu) != 0u) {
    }

    RCC_CR &= ~RCC_CR_PLLON;
    FLASH_ACR = 0u;
}
