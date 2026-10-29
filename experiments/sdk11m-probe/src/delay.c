/*
 * delay.c — задержка через SysTick, частота берётся из RCC.
 *
 * Один период — одна миллисекунда. При 168 МГц это 168000 тактов,
 * при 16 МГц — 16000; оба значения меньше 2^24. Задержка в 1000 мс
 * — это 1000 периодов, а не один free-run период: при 168 МГц
 * свободный период 0xFFFFFF равен всего 99.8 мс.
 */

#include "board.h"
#include "clock.h"
#include "stdlib.h"

void delay_ms(uint32_t ms)
{
    if (ms == 0u) {
        return;
    }

    uint32_t hz = clock_hz();
    if (hz == 0u) {
        hz = HSI_VALUE;
    }
    uint32_t per_ms = hz / 1000u;
    if (per_ms == 0u) {
        per_ms = 1u;
    }
    if (per_ms > 0x00FFFFFFu) {
        per_ms = 0x00FFFFFFu;
    }

    uint32_t saved_csr = SYST_CSR;
    uint32_t saved_rvr = SYST_RVR;
    uint32_t saved_cvr = SYST_CVR;

    uint32_t poll_csr = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE;
    if (saved_csr & SYST_CSR_TICKINT) {
        poll_csr |= SYST_CSR_TICKINT;
    }

    while (ms > 0u) {
        SYST_CSR = 0u;
        SYST_RVR = per_ms - 1u;
        SYST_CVR = 0u;
        SYST_CSR = poll_csr;

        while ((SYST_CSR & SYST_CSR_COUNTFLAG) == 0u) {
        }
        ms--;
    }

    SYST_CSR = 0u;
    SYST_RVR = saved_rvr;
    SYST_CVR = saved_cvr;
    SYST_CSR = saved_csr;
}
