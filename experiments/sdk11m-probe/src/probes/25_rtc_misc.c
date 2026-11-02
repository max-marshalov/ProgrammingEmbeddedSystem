/*
 * 25_rtc_misc.c — alarm 0, SRAM и EEPROM MCP79411.
 *
 * Проверки независимы: ошибка в одной секции не мешает следующим.
 * EEPROM 0x57 трогает только байты 0x00..0x07; EUI 0xF0..0xF7
 * не изменяется. Оригинальные значения восстанавливаются.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "rtc.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

#define RTC_ALARM_REG 0x0Au
#define RTC_ALM0WKDAY_REG 0x0Du
#define RTC_ALM0IF 0x08u
#define RTC_ALM0MSK_ALL 0x70u
#define RTC_CONTROL_ALM0EN 0x10u

#define EEPROM_ADDR 0x57u
#define EEPROM_TEST_ADDR 0x00u
#define EEPROM_TEST_LEN 8u
#define SRAM_ADDR 0x20u
#define SRAM_LEN 64u

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
}

static int read_regs(uint8_t addr, uint8_t reg, uint8_t *buf, uint32_t len)
{
    return i2c1_write_read(addr, &reg, 1u, buf, len);
}

static int write_regs(uint8_t addr, uint8_t reg,
                      const uint8_t *buf, uint32_t len)
{
    uint8_t out[65];

    if (len > 64u) {
        return I2C1_ERR_PARAM;
    }
    out[0] = reg;
    for (uint32_t i = 0u; i < len; i++) {
        out[i + 1u] = buf[i];
    }
    return i2c1_write(addr, out, len + 1u);
}

static void print_rc(const char *tag, int rc)
{
    print(tag);
    print("=");
    print_u32((uint32_t)rc);
    print("\n");
}

static int ensure_running(uint8_t raw[7])
{
    uint8_t set[7];
    int rc;

    rc = rtc_read(raw);
    if (rc != I2C1_OK) {
        return rc;
    }
    if (rtc_is_running(raw)) {
        return I2C1_OK;
    }

    set[RTC_REG_SEC] = rtc_u32_to_bcd(0u);
    set[RTC_REG_MIN] = rtc_u32_to_bcd(0u);
    set[RTC_REG_HOUR] = rtc_u32_to_bcd(12u);
    set[RTC_REG_WKDAY] = (uint8_t)(0x05u |
        (raw[RTC_REG_WKDAY] & RTC_WKDAY_VBATEN));
    set[RTC_REG_DATE] = rtc_u32_to_bcd(30u);
    set[RTC_REG_MONTH] = rtc_u32_to_bcd(10u);
    set[RTC_REG_YEAR] = rtc_u32_to_bcd(26u);

    rc = rtc_start(set);
    delay_ms(1100u);
    return rtc_read(raw);
}

static uint32_t is_leap(uint32_t year)
{
    return (year % 4u == 0u && (year % 100u != 0u || year % 400u == 0u));
}

static uint32_t days_in_month(uint32_t year, uint32_t month)
{
    static const uint8_t days[12] = {
        31u, 28u, 31u, 30u, 31u, 30u, 31u, 31u, 30u, 31u, 30u, 31u
    };
    if (month == 2u && is_leap(year)) {
        return 29u;
    }
    if (month < 1u || month > 12u) {
        return 31u;
    }
    return days[month - 1u];
}

/*
 * Alarm 0 на +5 секунд. Маска 111 сравнивает все поля, поэтому
 * будильник срабатывает один раз в конкретную дату/время.
 */
static void alarm_test(const uint8_t now[7])
{
    uint32_t sec = rtc_bcd_to_u32(now[RTC_REG_SEC] & 0x7Fu);
    uint32_t min = rtc_bcd_to_u32(now[RTC_REG_MIN]);
    uint32_t hour = rtc_bcd_to_u32(now[RTC_REG_HOUR] & 0x3Fu);
    uint32_t date = rtc_bcd_to_u32(now[RTC_REG_DATE] & 0x3Fu);
    uint32_t month = rtc_bcd_to_u32(now[RTC_REG_MONTH] & 0x1Fu);
    uint32_t year = 2000u + rtc_bcd_to_u32(now[RTC_REG_YEAR]);
    uint32_t wday = (uint32_t)(now[RTC_REG_WKDAY] & 0x07u);
    uint8_t alarm[6];
    uint8_t ctrl = 0u;
    uint8_t original_ctrl = 0u;
    uint8_t fired = 0u;
    int rc;

    sec += 5u;
    if (sec >= 60u) {
        sec -= 60u;
        min++;
        if (min >= 60u) {
            min = 0u;
            hour++;
            if (hour >= 24u) {
                hour = 0u;
                date++;
                if (date > days_in_month(year, month)) {
                    date = 1u;
                    month++;
                    if (month > 12u) {
                        month = 1u;
                        year++;
                    }
                }
                wday = (wday % 7u) + 1u;
            }
        }
    }

    alarm[0] = rtc_u32_to_bcd(sec);
    alarm[1] = rtc_u32_to_bcd(min);
    alarm[2] = rtc_u32_to_bcd(hour);
    alarm[3] = (uint8_t)(RTC_ALM0MSK_ALL | (wday & 0x07u));
    alarm[4] = rtc_u32_to_bcd(date);
    alarm[5] = rtc_u32_to_bcd(month);

    print("RTC_ALARM target=");
    print_u32(hour);
    print(":");
    print_u32(min);
    print(":");
    print_u32(sec);
    print(" date=");
    print_u32(date);
    print(".");
    print_u32(month);
    print(".");
    print_u32(year);
    print("\n");

    rc = read_regs(RTC_ADDR, RTC_REG_CONTROL, &original_ctrl, 1u);
    print_rc("RTC_ALARM ctrl_read", rc);
    if (rc != I2C1_OK) {
        return;
    }

    rc = write_regs(RTC_ADDR, RTC_ALARM_REG, alarm, sizeof(alarm));
    print_rc("RTC_ALARM write", rc);
    if (rc != I2C1_OK) {
        return;
    }

    ctrl = (uint8_t)(original_ctrl | RTC_CONTROL_ALM0EN);
    rc = write_regs(RTC_ADDR, RTC_REG_CONTROL, &ctrl, 1u);
    print_rc("RTC_ALARM enable", rc);
    if (rc != I2C1_OK) {
        return;
    }

    for (uint32_t i = 0u; i < 100u; i++) {
        uint8_t wkday = 0u;
        rc = read_regs(RTC_ADDR, RTC_ALM0WKDAY_REG, &wkday, 1u);
        if (rc != I2C1_OK) {
            print_rc("RTC_ALARM poll_err", rc);
            break;
        }
        if ((wkday & RTC_ALM0IF) != 0u) {
            fired = 1u;
            wkday &= (uint8_t)~RTC_ALM0IF;
            (void)write_regs(RTC_ADDR, RTC_ALM0WKDAY_REG, &wkday, 1u);
            break;
        }
        delay_ms(100u);
    }

    print("RTC_ALARM fired=");
    print_u32(fired);
    print("\n");
    (void)write_regs(RTC_ADDR, RTC_REG_CONTROL, &original_ctrl, 1u);
}

static uint32_t compare_bytes(const uint8_t *a, const uint8_t *b, uint32_t len)
{
    uint32_t mismatches = 0u;
    for (uint32_t i = 0u; i < len; i++) {
        if (a[i] != b[i]) {
            mismatches++;
        }
    }
    return mismatches;
}

static void sram_test(void)
{
    uint8_t original[SRAM_LEN];
    uint8_t pattern[SRAM_LEN];
    uint8_t readback[SRAM_LEN];
    uint32_t mismatches;
    int rc;

    rc = read_regs(RTC_ADDR, SRAM_ADDR, original, SRAM_LEN);
    print_rc("RTC_SRAM read", rc);
    if (rc != I2C1_OK) {
        return;
    }

    for (uint32_t i = 0u; i < SRAM_LEN; i++) {
        pattern[i] = (uint8_t)(0xA5u ^ i);
    }
    rc = write_regs(RTC_ADDR, SRAM_ADDR, pattern, SRAM_LEN);
    print_rc("RTC_SRAM write", rc);
    if (rc != I2C1_OK) {
        return;
    }

    rc = read_regs(RTC_ADDR, SRAM_ADDR, readback, SRAM_LEN);
    print_rc("RTC_SRAM reread", rc);
    if (rc != I2C1_OK) {
        return;
    }
    mismatches = compare_bytes(pattern, readback, SRAM_LEN);
    print("RTC_SRAM mismatches=");
    print_u32(mismatches);
    print("\n");

    rc = write_regs(RTC_ADDR, SRAM_ADDR, original, SRAM_LEN);
    print_rc("RTC_SRAM restore", rc);
    if (rc == I2C1_OK) {
        rc = read_regs(RTC_ADDR, SRAM_ADDR, readback, SRAM_LEN);
        print_rc("RTC_SRAM verify", rc);
        if (rc == I2C1_OK) {
            print("RTC_SRAM restore_mismatches=");
            print_u32(compare_bytes(original, readback, SRAM_LEN));
            print("\n");
        }
    }
}

static void eeprom_test(void)
{
    uint8_t original[EEPROM_TEST_LEN];
    uint8_t pattern[EEPROM_TEST_LEN];
    uint8_t readback[EEPROM_TEST_LEN];
    uint32_t mismatches;
    int rc;

    rc = read_regs(EEPROM_ADDR, EEPROM_TEST_ADDR, original, EEPROM_TEST_LEN);
    print_rc("RTC_EEPROM read", rc);
    if (rc != I2C1_OK) {
        return;
    }
    print("RTC_EEPROM original=");
    for (uint32_t i = 0u; i < EEPROM_TEST_LEN; i++) {
        print_byte(original[i]);
    }
    print("\n");

    for (uint32_t i = 0u; i < EEPROM_TEST_LEN; i++) {
        pattern[i] = (uint8_t)(0x5Au + i);
    }
    rc = write_regs(EEPROM_ADDR, EEPROM_TEST_ADDR, pattern, EEPROM_TEST_LEN);
    print_rc("RTC_EEPROM write", rc);
    if (rc != I2C1_OK) {
        return;
    }
    delay_ms(10u);

    rc = read_regs(EEPROM_ADDR, EEPROM_TEST_ADDR, readback, EEPROM_TEST_LEN);
    print_rc("RTC_EEPROM reread", rc);
    if (rc != I2C1_OK) {
        return;
    }
    mismatches = compare_bytes(pattern, readback, EEPROM_TEST_LEN);
    print("RTC_EEPROM mismatches=");
    print_u32(mismatches);
    print("\n");

    rc = write_regs(EEPROM_ADDR, EEPROM_TEST_ADDR, original, EEPROM_TEST_LEN);
    print_rc("RTC_EEPROM restore", rc);
    delay_ms(10u);
    if (rc == I2C1_OK) {
        rc = read_regs(EEPROM_ADDR, EEPROM_TEST_ADDR, readback,
                       EEPROM_TEST_LEN);
        print_rc("RTC_EEPROM verify", rc);
        if (rc == I2C1_OK) {
            print("RTC_EEPROM restore_mismatches=");
            print_u32(compare_bytes(original, readback, EEPROM_TEST_LEN));
            print("\n");
        }
    }
}

void probe_main(void)
{
    uint8_t now[7];
    int rc;

    print("PROBE rtc_misc\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print_rc("I2C init", rc);
    if (rc != I2C1_OK) {
        return;
    }

    rc = ensure_running(now);
    print_rc("RTC read", rc);
    if (rc != I2C1_OK) {
        return;
    }
    print("RTC now=");
    print_byte(now[RTC_REG_SEC] & 0x7Fu);
    print("\n");

    alarm_test(now);
    sram_test();
    eeprom_test();

    print("RTC_MISC done\n");
    trace_event(TRACE_I2C, 0xD25Cu, 1u);
}
