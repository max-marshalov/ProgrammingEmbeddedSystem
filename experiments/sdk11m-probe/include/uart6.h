#ifndef UART6_H
#define UART6_H

#include <stdint.h>

void uart_init(uint32_t pclk2, uint32_t baud);
void uart_putc(char c);
void uart_puts(const char *s);
void uart_put_u32(uint32_t v);
void uart_put_hex32(uint32_t v);
void uart_flush(void);
int uart_ready(void);
uint32_t uart_rx_status(void);
int uart_rx_ready(void);
int uart_rx_get(void);

#endif
