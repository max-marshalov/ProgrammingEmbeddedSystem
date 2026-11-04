/*
 * 16_i2c_map.c — карта I2C1 и идентификация устройств.
 *
 * Проба только читает: не сбрасывает OLED, не меняет конфигурацию
 * PCA9538 и не пишет в RTC/EEPROM. Это важно, чтобы не потерять
 * состояние RTC и не испортить калибровочные байты.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "pca9538.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

#define ADDR_OLED 0x3Cu
#define ADDR_EEPROM 0x57u
#define ADDR_IMU 0x6Au
#define ADDR_RTC 0x6Fu
#define ADDR_PCA_OLED 0x70u
#define ADDR_PCA_KEYPAD 0x71u
#define ADDR_MAG 0x1Cu

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
}

static void print_bytes(const uint8_t *buf, uint32_t len)
{
    for (uint32_t i = 0u; i < len; i++) {
        if (i != 0u) {
            print(" ");
        }
        print_byte(buf[i]);
    }
}

static uint32_t bcd(const uint8_t v)
{
    return (uint32_t)(v >> 4) * 10u + (uint32_t)(v & 0x0Fu);
}

static int read_regs(uint8_t addr, uint8_t reg, uint8_t *buf, uint32_t len)
{
    return i2c1_write_read(addr, &reg, 1u, buf, len);
}

static void map_imu(uint8_t addr, const char *name)
{
    uint8_t who = 0u;
    int rc = read_regs(addr, 0x0Fu, &who, 1u);
    if (rc != I2C1_OK) {
        print("MAP 0x");
        print_hex(addr);
        print(" ");
        print(name);
        print(" read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }
    print("MAP 0x");
    print_hex(addr);
    print(" ");
    print(name);
    print(" who=0x");
    print_byte(who);
    print("\n");
}

static void map_rtc(void)
{
    uint8_t t[7];
    int rc = read_regs(ADDR_RTC, 0x00u, t, sizeof(t));

    if (rc != I2C1_OK) {
        print("MAP 0x6f rtc read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }

    print("MAP 0x6f rtc raw=");
    print_bytes(t, sizeof(t));
    print("\n");
    print("MAP 0x6f time=");
    print_u32(bcd(t[2] & 0x3Fu));
    print(":");
    print_u32(bcd(t[1]));
    print(":");
    print_u32(bcd(t[0] & 0x7Fu));
    print(" date=");
    print_u32(bcd(t[4] & 0x3Fu));
    print(".");
    print_u32(bcd(t[5] & 0x1Fu));
    print(".");
    print_u32(2000u + bcd(t[6]));
    print(" wday=");
    print_u32((uint32_t)(t[3] & 0x07u));
    print(" st=");
    print_u32((uint32_t)((t[0] >> 7) & 1u));
    print(" oscrun=");
    print_u32((uint32_t)((t[3] >> 5) & 1u));
    print(" pwr=");
    print_u32((uint32_t)((t[3] >> 4) & 1u));
    print(" vbat=");
    print_u32((uint32_t)((t[3] >> 3) & 1u));
    print("\n");
}

static void map_eeprom(void)
{
    uint8_t word;
    uint8_t data[8];
    int rc;

    word = 0x00u;
    rc = i2c1_write_read(ADDR_EEPROM, &word, 1u, data, sizeof(data));
    if (rc == I2C1_OK) {
        print("MAP 0x57 eeprom[00..07]=");
        print_bytes(data, sizeof(data));
        print("\n");
    } else {
        print("MAP 0x57 eeprom read_err=");
        print_u32((uint32_t)rc);
        print("\n");
    }

    /* Защищённая область MCP79411: EUI-48 в 0xF0..0xF7. */
    word = 0xF0u;
    rc = i2c1_write_read(ADDR_EEPROM, &word, 1u, data, sizeof(data));
    if (rc == I2C1_OK) {
        print("MAP 0x57 eui[F0..F7]=");
        print_bytes(data, sizeof(data));
        print("\n");
    } else {
        print("MAP 0x57 eui read_err=");
        print_u32((uint32_t)rc);
        print("\n");
    }
}

static void map_pca(uint8_t addr, const char *name)
{
    uint8_t config = 0u;
    uint8_t input = 0u;
    int rc;

    rc = pca9538_read(addr, PCA9538_REG_CONFIG, &config);
    if (rc != I2C1_OK) {
        print("MAP 0x");
        print_hex(addr);
        print(" ");
        print(name);
        print(" read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }
    (void)pca9538_read(addr, PCA9538_REG_INPUT, &input);
    print("MAP 0x");
    print_hex(addr);
    print(" ");
    print(name);
    print(" config=0x");
    print_byte(config);
    print(" input=0x");
    print_byte(input);
    print("\n");
}

void probe_main(void)
{
    uint32_t found = 0u;
    uint32_t flags = 0u;
    int rc;

    print("PROBE i2c_map\n");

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

    for (uint32_t addr = 0x08u; addr <= 0x77u; addr++) {
        if (i2c1_probe((uint8_t)addr) == 0) {
            continue;
        }
        found++;
        print("I2C ACK 0x");
        print_hex(addr);
        print("\n");

        if (addr == ADDR_OLED) {
            flags |= 1u << 0;
            print("MAP 0x3c oled\n");
        } else if (addr == ADDR_PCA_OLED) {
            flags |= 1u << 1;
            map_pca(ADDR_PCA_OLED, "pca_oled");
        } else if (addr == ADDR_PCA_KEYPAD) {
            flags |= 1u << 2;
            map_pca(ADDR_PCA_KEYPAD, "pca_keypad");
        } else if (addr == ADDR_RTC) {
            flags |= 1u << 3;
            map_rtc();
        } else if (addr == ADDR_IMU) {
            flags |= 1u << 4;
            map_imu(ADDR_IMU, "imu");
        } else if (addr == ADDR_MAG) {
            flags |= 1u << 5;
            map_imu(ADDR_MAG, "mag");
        } else if (addr == ADDR_EEPROM) {
            flags |= 1u << 6;
            map_eeprom();
        }
    }

    print("I2C found=");
    print_u32(found);
    print(" flags=0x");
    print_hex(flags);
    print("\n");

    if ((flags & 0x07u) == 0x07u &&
        (flags & (1u << 3)) != 0u &&
        (flags & (1u << 4)) != 0u &&
        (flags & (1u << 5)) != 0u) {
        print("I2C map OK\n");
    } else {
        print("I2C map PARTIAL\n");
    }

    trace_event(TRACE_I2C, found, flags);
}
