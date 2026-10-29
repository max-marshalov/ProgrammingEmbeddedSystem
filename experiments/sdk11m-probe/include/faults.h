#ifndef FAULTS_H
#define FAULTS_H

#include <stdint.h>

/* Код последней языковой ошибки. 0 — ошибки не было. */
extern volatile uint32_t luch_error_code;

/* Единая точка языковых ошибок: код в R0 на границе вызова,
 * затем durable-запись в luch_error_code, UART, trace и BKPT. */
void __luch_trap(uint32_t code) __attribute__((noreturn));

/* Останов для отладчика/стенда. noinline — чтобы gdb мог ставить
 * точку останова на hw_park и забирать управление после прогона. */
void hw_park(void) __attribute__((noinline, noreturn));

#endif
