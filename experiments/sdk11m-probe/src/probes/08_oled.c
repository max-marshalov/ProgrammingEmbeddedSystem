/*
 * 08_oled.c — первая проверка SSD1306: reset, init, рамка, текст.
 *
 * Пользователь смотрит на экран после каждого шага. В UART пишутся
 * только факты и время полного кадра, чтобы можно было сравнить
 * 100 и 400 кГц без участия человека.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "oled.h"
#include "stdlib.h"
#include "trace.h"

static void report_flush(const char *label)
{
    uint32_t hz = clock_hz();
    uint32_t start = board_cycles();
    int rc = oled_flush();
    uint32_t cycles = board_cycles() - start;
    uint32_t ms = (hz != 0u) ? cycles / (hz / 1000u) : 0u;

    print(label);
    print(" rc=");
    print_u32((uint32_t)rc);
    print(" cycles=");
    print_u32(cycles);
    print(" ms=");
    print_u32(ms);
    print("\n");
}

static void checkerboard(void)
{
    for (uint32_t page = 0u; page < OLED_PAGES; page++) {
        uint8_t pattern = ((page & 1u) == 0u) ? 0xAAu : 0x55u;
        for (uint32_t x = 0u; x < OLED_WIDTH; x++) {
            g_oled_fb[page * OLED_WIDTH + x] = pattern;
        }
    }
}

void probe_main(void)
{
    int rc;
    uint32_t hz = clock_hz();

    print("PROBE oled\n");

    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print(" hz=");
    print_u32(i2c1_speed_hz());
    print("\n");
    if (rc != I2C1_OK) {
        trace_event(TRACE_I2C, 0u, (uint32_t)rc);
        return;
    }

    rc = oled_init();
    print("OLED init=");
    print_u32((uint32_t)rc);
    print(" addr=0x");
    print_hex(OLED_I2C_ADDR);
    print("\n");
    if (rc != I2C1_OK) {
        trace_event(TRACE_I2C, 1u, (uint32_t)rc);
        return;
    }

    /* 1. Все пиксели выключены. */
    oled_clear();
    report_flush("OLED all-off");
    delay_ms(400u);

    /* 2. Все пиксели включены: пользователь видит белый экран. */
    oled_fill(0xFFu);
    report_flush("OLED all-on");
    delay_ms(1000u);

    /* 3. Шахматка: проверка страниц и ориентации. */
    checkerboard();
    report_flush("OLED checker");
    delay_ms(1000u);

    /* 4. Текст: читаемость и ориентация. */
    oled_clear();
    oled_text(0u, 0u, "LUCH");
    oled_text(0u, 16u, "F427");
    oled_text(0u, 32u, "I2C OK");
    oled_text(0u, 48u, "128X64");
    report_flush("OLED text");
    delay_ms(1500u);

    /* 5. Быстрый режим: тот же кадр на 400 кГц. */
    rc = i2c1_init(clock_apb1_hz(), 400000u);
    print("I2C 400k init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc == I2C1_OK) {
        for (uint32_t pass = 0u; pass < 5u; pass++) {
            report_flush("OLED text-400k");
            if (i2c1_last_error() != I2C1_OK) {
                break;
            }
        }
        if (i2c1_last_error() != I2C1_OK) {
            print("I2C 400k FAIL code=");
            print_u32((uint32_t)i2c1_last_error());
            print("\n");
            rc = i2c1_init(clock_apb1_hz(), 100000u);
            print("I2C fallback100=");
            print_u32((uint32_t)rc);
            print("\n");
            if (rc == I2C1_OK) {
                (void)oled_flush();
            }
        }
    }

    trace_event(TRACE_I2C, 2u, hz);
    delay_ms(4000u);
}
