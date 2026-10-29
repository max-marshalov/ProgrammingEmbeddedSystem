#ifndef STDLIB_H
#define STDLIB_H

#include <stdint.h>

void led_init(void);
void led(uint32_t id, int on);
void delay_ms(uint32_t ms);
void print(const char *s);
void print_u32(uint32_t v);
void print_hex(uint32_t v);

#endif
