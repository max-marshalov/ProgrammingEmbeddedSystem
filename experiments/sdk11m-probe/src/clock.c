/*
 * clock.c — чтение фактического дерева тактов из RCC.
 *
 * Ни одна проба не должна полагаться на константу BOARD_HCLK_HZ:
 * после сброса standalone-плата работает от HSI 16 МГц, cLab — от
 * HSE 25 МГц, а flash-профиль может поднять PLL до 168 МГц.
 * Поэтому частота всегда вычисляется из регистров.
 */

#include "board.h"
#include "clock.h"

volatile uint32_t g_clock_fallback;

static uint32_t ahb_divider(uint32_t cfgr)
{
    uint32_t hpre = (cfgr >> 4u) & 0xFu;
    if (hpre < 8u) {
        return 1u;
    }
    switch (hpre) {
    case 8u: return 2u;
    case 9u: return 4u;
    case 10u: return 8u;
    case 11u: return 16u;
    case 12u: return 64u;
    case 13u: return 128u;
    case 14u: return 256u;
    default: return 512u;
    }
}

static uint32_t apb_divider(uint32_t value)
{
    if (value < 4u) {
        return 1u;
    }
    switch (value) {
    case 4u: return 2u;
    case 5u: return 4u;
    case 6u: return 8u;
    default: return 16u;
    }
}

uint32_t clock_hz(void)
{
    uint32_t cfgr = RCC_CFGR;
    uint32_t sws = (cfgr >> 2u) & 0x3u;
    uint32_t sys;

    if (sws == 0u) {
        sys = HSI_VALUE;
    } else if (sws == 1u) {
        sys = HSE_VALUE;
    } else if (sws == 2u) {
        uint32_t pllcfgr = RCC_PLLCFGR;
        uint32_t pllm = pllcfgr & 0x3Fu;
        uint32_t plln = (pllcfgr >> 6u) & 0x1FFu;
        uint32_t pllp = (((pllcfgr >> 16u) & 0x3u) + 1u) * 2u;
        uint32_t src = ((pllcfgr >> 22u) & 1u) ? HSE_VALUE : HSI_VALUE;

        if (pllm == 0u || pllp == 0u) {
            return 0u;
        }
        /* Для допустимых PLLM/PLLN VCO <= 3.456 ГГц и помещается
         * в uint32_t; 64-битное деление потянуло бы __aeabi_uldivmod. */
        sys = ((src / pllm) * plln) / pllp;
    } else {
        return 0u;
    }

    return sys / ahb_divider(cfgr);
}

uint32_t clock_apb1_hz(void)
{
    return clock_hz() / apb_divider((RCC_CFGR >> 10u) & 0x7u);
}

uint32_t clock_apb2_hz(void)
{
    return clock_hz() / apb_divider((RCC_CFGR >> 13u) & 0x7u);
}
