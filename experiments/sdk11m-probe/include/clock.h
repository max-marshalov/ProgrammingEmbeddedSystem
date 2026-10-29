/*
 * clock.h — выбор и измерение дерева тактов.
 *
 * clock_init() реализуется одним из файлов clock_*.c и выбирается
 * при сборке: reset (ничего не трогать), hsi16, pll168.
 *
 * clock_hz() всегда читает RCC и возвращает фактическую частоту,
 * а не константу: именно это отличает standalone-профиль от cLab,
 * где такт задаёт загрузчик.
 */

#ifndef CLOCK_H
#define CLOCK_H

#include <stdint.h>

void clock_init(void);
uint32_t clock_hz(void);
uint32_t clock_apb1_hz(void);
uint32_t clock_apb2_hz(void);

/* 1, если PLL/HSE не поднялись и runtime откатился на HSI 16 МГц. */
extern volatile uint32_t g_clock_fallback;

#endif
