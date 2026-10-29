/*
 * print.c — минимальный текстовый вывод в USART6.
 *
 * Сигнатура print(str) повторяет единственную форму, совместимую
 * со stdlib_spec: без varargs и без конкатенации. Числа выводятся
 * отдельными функциями — это материал для решения о print.
 */

#include "stdlib.h"
#include "uart6.h"

void print(const char *s)
{
    uart_puts(s);
}

void print_u32(uint32_t v)
{
    uart_put_u32(v);
}

void print_hex(uint32_t v)
{
    uart_put_hex32(v);
}
