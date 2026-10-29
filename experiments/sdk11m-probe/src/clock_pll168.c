/*
 * clock_pll168.c — вариант B: HSE 25 МГц -> PLL -> 168 МГц.
 *
 * Значения взяты из vendor SystemClock_Config SDK_cLAB:
 *   PLLM = 25, PLLN = 336, PLLP = 2, PLLQ = 4.
 *   VCO = 25/25 * 336 = 336 МГц, SYSCLK = 168 МГц.
 *   AHB /1 = 168, APB1 /4 = 42, APB2 /2 = 84.
 *
 * При 168 МГц обязательны 5 wait states flash (VDD 2.7..3.6 В),
 * иначе выборка инструкций ломается. При любой ошибке HSE/PLL
 * runtime не падает, а откатывается на HSI 16 и выставляет
 * g_clock_fallback — это позволяет пробе отличить «PLL не поднялся»
 * от «ядро упало».
 */

#include "board.h"
#include "clock.h"

#define PLLM 25u
#define PLLN 336u
#define PLLP 0u /* 00 = /2 */
#define PLLQ 4u

#define PLLCFGR_VALUE ((PLLM << 0u) | (PLLN << 6u) | (PLLP << 16u) | \
                       (1u << 22u) | (PLLQ << 24u))

#define CFGR_PLL_168 ((2u << 0u) | (5u << 10u) | (4u << 13u))

static int wait_set(volatile uint32_t *reg, uint32_t mask, uint32_t want)
{
    for (volatile uint32_t i = 0; i < 2000000u; i++) {
        if ((*reg & mask) == want) {
            return 1;
        }
    }
    return 0;
}

static void fallback_to_hsi(void)
{
    RCC_CFGR = 0u;
    FLASH_ACR = 0u;
    g_clock_fallback = 1u;
}

void clock_init(void)
{
    g_clock_fallback = 0u;

    /* 1. HSE 25 МГц. */
    RCC_CR |= RCC_CR_HSEON;
    if (!wait_set(&RCC_CR, RCC_CR_HSERDY, RCC_CR_HSERDY)) {
        fallback_to_hsi();
        return;
    }

    /* 2. Пока работаем от HSI, без делителей. */
    RCC_CFGR = 0u;
    while ((RCC_CFGR & 0xCu) != 0u) {
    }

    /* 3. PLL: 25/25 * 336 / 2 = 168 МГц. */
    RCC_PLLCFGR = PLLCFGR_VALUE;

    /* 4. Wait states до переключения, а не после. */
    FLASH_ACR = FLASH_ACR_LATENCY_5WS | FLASH_ACR_PRFTEN |
                FLASH_ACR_ICEN | FLASH_ACR_DCEN;

    RCC_CR |= RCC_CR_PLLON;
    if (!wait_set(&RCC_CR, RCC_CR_PLLRDY, RCC_CR_PLLRDY)) {
        fallback_to_hsi();
        return;
    }

    /* 5. Переключение на PLL: SW=10, APB1=/4, APB2=/2, AHB=/1. */
    RCC_CFGR = CFGR_PLL_168;
    if (!wait_set(&RCC_CFGR, 0xCu, 0x8u)) {
        fallback_to_hsi();
        return;
    }
}
