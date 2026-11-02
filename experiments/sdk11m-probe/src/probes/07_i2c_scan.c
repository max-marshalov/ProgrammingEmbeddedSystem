/*
 * 07_i2c_scan.c — какие устройства отвечают на I2C1.
 *
 * Ожидаемые адреса: 0x3C (SSD1306), 0x70 (PCA9538 reset/keypad),
 * 0x71 (PCA9538 keypad). Сканер не трогает OLED и не меняет
 * конфигурацию расширителей: только адресует их и проверяет ACK.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "pca9538.h"
#include "stdlib.h"
#include "trace.h"

static int scan_one(uint8_t addr)
{
    int ok = i2c1_probe(addr);
    if (ok) {
        print("I2C ACK 0x");
        print_hex(addr);
        print("\n");
        return 1;
    }
    if (i2c1_last_error() != I2C1_ERR_ADDR) {
        print("I2C ERR 0x");
        print_hex(addr);
        print(" code=");
        print_u32((uint32_t)i2c1_last_error());
        print("\n");
    }
    return 0;
}

void probe_main(void)
{
    uint32_t found = 0u;
    int oled;
    int reset;
    int keypad;

    print("PROBE i2c_scan\n");

    int rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print(" hz=");
    print_u32(i2c1_speed_hz());
    print("\n");
    if (rc != I2C1_OK) {
        trace_event(TRACE_I2C, 0u, (uint32_t)rc);
        return;
    }

    oled = 0;
    reset = 0;
    keypad = 0;
    for (uint32_t addr = 0x08u; addr <= 0x77u; addr++) {
        if (scan_one((uint8_t)addr)) {
            found++;
            if (addr == OLED_I2C_ADDR) {
                oled = 1;
            } else if (addr == PCA9538_OLED_ADDR) {
                reset = 1;
            } else if (addr == PCA9538_KEYPAD_ADDR) {
                keypad = 1;
            }
        }
    }

    print("I2C found=");
    print_u32(found);
    print("\n");
    print("I2C expect oled=");
    print_u32((uint32_t)oled);
    print(" reset=");
    print_u32((uint32_t)reset);
    print(" keypad=");
    print_u32((uint32_t)keypad);
    print("\n");

    if (reset) {
        uint8_t config = 0u;
        uint8_t inputs = 0u;
        rc = pca9538_read(PCA9538_OLED_ADDR, PCA9538_REG_CONFIG, &config);
        if (rc == I2C1_OK) {
            print("PCA70 config=0x");
            print_hex(config);
            print("\n");
        }
        rc = pca9538_read(PCA9538_OLED_ADDR, PCA9538_REG_INPUT, &inputs);
        if (rc == I2C1_OK) {
            print("PCA70 input=0x");
            print_hex(inputs);
            print("\n");
        }
    }

    if (oled && reset && keypad) {
        print("I2C scan OK\n");
    } else {
        print("I2C scan FAIL\n");
    }

    trace_event(TRACE_I2C, found,
                ((uint32_t)oled << 2) | ((uint32_t)reset << 1) |
                    (uint32_t)keypad);
}
