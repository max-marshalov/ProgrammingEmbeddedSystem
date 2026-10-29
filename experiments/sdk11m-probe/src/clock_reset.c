/*
 * clock_reset.c — вариант «ничего не трогать».
 *
 * Нужен ровно для одного вопроса: что оставляет после сброса
 * standalone-плата. UART и delay работают от фактического HSI 16 МГц,
 * который читает clock_hz().
 */

#include "clock.h"

void clock_init(void)
{
    g_clock_fallback = 0u;
}
