#ifndef TRACE_H
#define TRACE_H

#include <stdint.h>

#define HW_TRACE_BASE 0x10000000u
#define HW_TRACE_MAGIC 0x4C554348u /* "LUCH" */
#define HW_TRACE_CAP 2048u

#define TRACE_BOOT 1u
#define TRACE_CLOCK 2u
#define TRACE_WORK 3u
#define TRACE_DELAY 4u
#define TRACE_UART 5u
#define TRACE_ERROR 6u
#define TRACE_LED 7u
#define TRACE_DONE 8u
#define TRACE_IRQ 9u
#define TRACE_I2C 10u
#define TRACE_CRITICAL 11u

void trace_init(void);
void trace_event(uint32_t tag, uint32_t a, uint32_t b);
void trace_finish(void);
uint32_t trace_count(void);

#endif
