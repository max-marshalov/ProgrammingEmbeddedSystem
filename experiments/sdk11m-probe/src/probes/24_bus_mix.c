/*
 * 24_bus_mix.c — совместная работа OLED и клавиатуры на I2C1.
 *
 * Проверяет repeated-start и восстановление ACK при чередовании
 * полноэкранной записи SSD1306 и сканирования PCA9538 0x71.
 * Пользовательский ввод не нужен.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "keypad.h"
#include "oled.h"
#include "stdlib.h"
#include "trace.h"

#define LOOPS 20u

void probe_main(void)
{
    uint16_t mask = 0u;
    uint32_t errors = 0u;
    uint32_t start;
    int rc;

    print("PROBE bus_mix\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = oled_init();
    print("OLED init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = keypad_init(PCA9538_KEYPAD_ADDR);
    print("KEYPAD init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    start = DWT_CYCCNT;
    for (uint32_t i = 0u; i < LOOPS; i++) {
        oled_fill((i & 1u) ? 0xFFu : 0x00u);
        if (oled_flush() != I2C1_OK) {
            errors++;
        }
        if (keypad_scan(&mask) != I2C1_OK) {
            errors++;
        }
        if ((i % 5u) == 4u) {
            print("BUSMIX i=");
            print_u32(i + 1u);
            print(" errors=");
            print_u32(errors);
            print(" mask=0x");
            print_hex(mask);
            print("\n");
        }
    }
    keypad_restore();

    print("BUSMIX loops=");
    print_u32(LOOPS);
    print(" errors=");
    print_u32(errors);
    print(" cycles=");
    print_u32(DWT_CYCCNT - start);
    print("\n");
    trace_event(TRACE_I2C, LOOPS, errors);
}
