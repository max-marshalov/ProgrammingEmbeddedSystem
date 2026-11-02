/*
 * 14_critical_uart.c — USART6 RX при короткой и длинной маске.
 *
 * Короткая маска (1 мс) не должна приводить к overrun: после выхода
 * проба 100 мс вычитывает поток, который приходит с хоста.
 * Длинная маска (200 мс) останавливает вычитывание, у USART6 всего
 * один RX-регистр, поэтому ожидается ORE и потеря большей части
 * 500 байт. Хост шлёт байты по строкам short_ready/long_ready.
 */

#include "board.h"
#include "clock.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

static uint32_t drain_ms(uint32_t ms)
{
    uint32_t count = 0u;
    uint32_t cycles = (clock_hz() / 1000u) * ms;
    uint32_t start = board_cycles();
    while ((uint32_t)(board_cycles() - start) < cycles) {
        while (uart_rx_ready()) {
            (void)uart_rx_get();
            count++;
        }
    }
    return count;
}

void probe_main(void)
{
    print("PROBE critical_uart\n");

    print("UART short_ready\n");
    uart_flush();
    uint32_t s1 = critical_enter();
    uint32_t t1 = board_cycles();
    while ((uint32_t)(board_cycles() - t1) < (clock_hz() / 1000u)) {
    }
    critical_exit(s1);

    uint32_t short_sr = uart_rx_status();
    uint32_t short_count = drain_ms(100u);

    print("UART short count=");
    print_u32(short_count);
    print(" sr=");
    print_hex(short_sr);
    print("\n");

    print("UART long_ready\n");
    uart_flush();
    uint32_t s2 = critical_enter();
    uint32_t t2 = board_cycles();
    uint32_t hold_cycles = (clock_hz() / 1000u) * 200u;
    while ((uint32_t)(board_cycles() - t2) < hold_cycles) {
    }
    critical_exit(s2);

    uint32_t long_sr = uart_rx_status();
    uint32_t long_count = drain_ms(20u);

    print("UART long count=");
    print_u32(long_count);
    print(" sr=");
    print_hex(long_sr);
    print("\n");

    trace_event(TRACE_CRITICAL, short_count, short_sr);
    trace_event(TRACE_CRITICAL, long_count, long_sr);
}
