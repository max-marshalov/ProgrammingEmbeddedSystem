/*
 * delay.c — задержка через SysTick.
 *
 * Опрос COUNTFLAG: перепрограммировать счётчик на миллисекунду
 * и ждать флага. Работает без прерываний, что важно — прерывания
 * в проекте включаются и выключаются вручную, и полагаться на
 * обработчик SysTick в цикле ожидания нельзя.
 *
 * Проблема, на которую здесь легко наступить: SysTick один на всю
 * систему, и delay_ms перенастраивает его под короткий период.
 * Если после delay_ms оставить RVR = CYCLES_PER_MS - 1, то
 * свободный счётчик в g_systick_ticks будет тикать раз в
 * миллисекунду вместо раза в секунду, и любые измерения через
 * g_systick_ticks после задержки окажутся в тысячу раз
 * неправильными. Поэтому исходные регистры сохраняются
 * и восстанавливаются.
 */

#include "board.h"
#include "stdlib.h"

/* Компилятор делит на BOARD_HCLK_HZ при подстановке, поэтому
 * 25000000/1000 = 25000 попадает в литерал сразу. */
#define CYCLES_PER_MS (BOARD_HCLK_HZ / 1000u)

/* Период свободного режима: 2^24 тактов. Дублирует SYST_RVR_FREE из
 * board.c: значение нужно здесь, чтобы восстановить счётчик после
 * задержки. */
#define SYST_RVR_FREE 0x00FFFFFFu

void delay_ms(uint32_t ms)
{
    if (ms == 0u) {
        return;
    }

    /*
     * CLKSOURCE — источник тактов (процессор), ENABLE — запуск
     * счётчика. Без ENABLE счётчик стоит, COUNTFLAG не выставляется
     * и цикл ожидания никогда не заканчивается. Отладка: программа
     * зависает в while ниже, а в gdb виден delay_ms.
     */
    uint32_t saved_csr = SYST_CSR;
    uint32_t saved_rvr = SYST_RVR;
    uint32_t saved_cvr = SYST_CVR;

    /*
     * TICKINT сохраняется, а не сбрасывается. Задержка не должна
     * молча отключать прерывания: иначе измерение внутри delay_ms
     * (например, сколько прерываний SysTick накопилось за 100 мс —
     * именно так проверяется VTOR в пробе 03) увидит ноль, хотя
     * прерывания настроены и работают.
     */
    uint32_t poll_csr = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE;
    if (saved_csr & SYST_CSR_TICKINT) {
        poll_csr |= SYST_CSR_TICKINT;
    }

    while (ms > 0u) {
        SYST_CSR = 0u;
        SYST_RVR = CYCLES_PER_MS - 1u;
        SYST_CVR = 0u;
        SYST_CSR = poll_csr;

        /* COUNTFLAG обнуляется при чтении CSR, поэтому читаем
         * в цикле и полагаемся только на этот флаг. */
        while ((SYST_CSR & SYST_CSR_COUNTFLAG) == 0u) {
        }
        ms--;
    }

    SYST_CSR = 0u;
    SYST_RVR = saved_rvr ? saved_rvr : SYST_RVR_FREE;
    SYST_CVR = saved_cvr;
    SYST_CSR = saved_csr;
}