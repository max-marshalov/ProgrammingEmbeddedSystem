/*
 * 01_clock_ab.c — сравнение A (HSI 16) и B (HSE 25 -> PLL 168).
 *
 * Один и тот же исходник собирается с CLOCK=hsi16 и CLOCK=pll168.
 * Меряется:
 *   - фактическая частота из RCC;
 *   - стоимость фиксированной нагрузки в тактах DWT;
 *   - delay_ms(1/10/100/1000) против ожидания hz*ms/1000;
 *   - целостность 512 байт, отправленных в UART6;
 *   - мигание LED1 (визуальная проверка, что задержка живая).
 *
 * Такты DWT при 168 МГц не переполняются на 1000 мс: 168e6 < 2^32.
 */

#include "board.h"
#include "clock.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

static void print_signed_diff(int32_t v)
{
    if (v < 0) {
        print("-");
        print_u32((uint32_t)(-v));
    } else {
        print_u32((uint32_t)v);
    }
}

void probe_main(void)
{
    print("PROBE clock_ab clock=" CLOCK_NAME "\n");

    print("CLOCK hz=");
    print_u32(clock_hz());
    print(" apb1=");
    print_u32(clock_apb1_hz());
    print(" apb2=");
    print_u32(clock_apb2_hz());
    print(" fallback=");
    print_u32(g_clock_fallback);
    print("\n");

    print("RCC CR=");
    print_hex(RCC_CR);
    print(" PLLCFGR=");
    print_hex(RCC_PLLCFGR);
    print(" CFGR=");
    print_hex(RCC_CFGR);
    print(" ACR=");
    print_hex(FLASH_ACR);
    print("\n");

    /*
     * Нагрузка: 1e6 итераций, зависимая от индекса. Результат
     * печатается, чтобы компилятор не выбросил цикл.
     */
    volatile uint32_t acc = 0u;
    uint32_t t0 = board_cycles();
    for (uint32_t i = 0u; i < 1000000u; i++) {
        acc += (i ^ (i >> 3u)) + 1u;
    }
    uint32_t t1 = board_cycles();

    print("WORKLOAD cycles=");
    print_u32(t1 - t0);
    print(" acc=");
    print_hex(acc);
    print("\n");
    trace_event(TRACE_WORK, t1 - t0, acc);

    static const uint32_t delays[] = {1u, 10u, 100u, 1000u};
    for (uint32_t i = 0u; i < sizeof(delays) / sizeof(delays[0]); i++) {
        uint32_t ms = delays[i];
        uint32_t hz = clock_hz();
        uint32_t c0 = board_cycles();
        delay_ms(ms);
        uint32_t c1 = board_cycles();

        uint32_t cycles = c1 - c0;
        uint32_t expected = (hz / 1000u) * ms;
        int32_t diff = (int32_t)(cycles - expected);

        print("DELAY ms=");
        print_u32(ms);
        print(" cycles=");
        print_u32(cycles);
        print(" expected=");
        print_u32(expected);
        print(" diff=");
        print_signed_diff(diff);
        print("\n");
        trace_event(TRACE_DELAY, ms, cycles);
    }

    print("UART_BEGIN\n");
    for (uint32_t i = 0u; i < 512u; i++) {
        uart_putc((char)('A' + (char)(i % 26u)));
    }
    print("\nUART_END\n");
    print("UART bytes=512\n");
    trace_event(TRACE_UART, 512u, 0u);

    for (uint32_t i = 0u; i < 3u; i++) {
        led(1, 1);
        delay_ms(100u);
        led(1, 0);
        delay_ms(100u);
    }
    trace_event(TRACE_LED, 3u, 0u);

    print("DONE_PROBE\n");
}
