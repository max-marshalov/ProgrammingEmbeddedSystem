/*
 * 17_keypad.c — матрица 4x3 через PCA9538 0x71.
 *
 * Проба работает 20 секунд и печатает каждое изменение маски.
 * Идентификатор кнопки: id = row * 3 + col, строки P0..P3,
 * столбцы P4..P6. Пользователь нажимает все 12 кнопок, затем
 * проверяет удержание и одновременные нажатия.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "keypad.h"
#include "stdlib.h"

#define RUN_MS 20000u
#define SCAN_MS 5u

static uint32_t now_ms(uint32_t start)
{
    uint32_t cycles = DWT_CYCCNT - start;
    return cycles / (clock_hz() / 1000u);
}

void probe_main(void)
{
    uint16_t previous = 0u;
    uint16_t mask = 0u;
    uint32_t start;
    uint32_t elapsed = 0u;
    int rc;

    print("PROBE keypad\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print(" hz=");
    print_u32(i2c1_speed_hz());
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = keypad_init(PCA9538_KEYPAD_ADDR);
    print("KEYPAD init=");
    print_u32((uint32_t)rc);
    print(" run_ms=");
    print_u32(RUN_MS);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    print("KEYPAD ready: press top-left to start the 20 s scan\n");
    for (uint32_t wait = 0u; wait < 30000u; wait += SCAN_MS) {
        rc = keypad_scan(&mask);
        if (rc != I2C1_OK) {
            print("KEYPAD scan_err=");
            print_u32((uint32_t)rc);
            print("\n");
            keypad_restore();
            return;
        }
        if (mask != 0u) {
            break;
        }
        delay_ms(SCAN_MS);
    }
    if (mask == 0u) {
        print("KEYPAD start timeout\n");
        keypad_restore();
        return;
    }
    print("KEYPAD scan started\n");
    start = DWT_CYCCNT;

    while (elapsed < RUN_MS) {
        rc = keypad_scan(&mask);
        if (rc != I2C1_OK) {
            print("KEYPAD scan_err=");
            print_u32((uint32_t)rc);
            print("\n");
            break;
        }

        if (mask != previous) {
            uint16_t changed = (uint16_t)(mask ^ previous);
            print("KEY t=");
            print_u32(elapsed);
            print(" mask=0x");
            print_hex(mask);
            print("\n");

            for (uint32_t id = 0u; id < KEYPAD_KEY_COUNT; id++) {
                uint16_t bit = (uint16_t)(1u << id);
                if ((changed & bit) != 0u) {
                    print("KEY id=");
                    print_u32(id);
                    print(((mask & bit) != 0u) ? " down\n" : " up\n");
                }
            }
            previous = mask;
        }

        delay_ms(SCAN_MS);
        elapsed = now_ms(start);
    }

    keypad_restore();
    print("KEYPAD done\n");
}
