/*
 * 18_rtc.c — запуск и первичная проверка MCP79411 RTCC.
 *
 * Если RTC уже идёт, время не перезаписывается. Если стоит,
 * выставляется 2026-10-30 12:00:00 (пятница), затем проверяется,
 * что секунды увеличиваются.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "rtc.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
}

static void print_raw(const uint8_t raw[7])
{
    for (uint32_t i = 0u; i < 7u; i++) {
        if (i != 0u) {
            print(" ");
        }
        print_byte(raw[i]);
    }
}

static void print_time(const char *tag, const uint8_t raw[7])
{
    print(tag);
    print(" raw=");
    print_raw(raw);
    print("\n");
    print(tag);
    print(" time=");
    print_u32(rtc_bcd_to_u32(raw[RTC_REG_HOUR] & 0x3Fu));
    print(":");
    print_u32(rtc_bcd_to_u32(raw[RTC_REG_MIN]));
    print(":");
    print_u32(rtc_bcd_to_u32(raw[RTC_REG_SEC] & 0x7Fu));
    print(" date=");
    print_u32(rtc_bcd_to_u32(raw[RTC_REG_DATE] & 0x3Fu));
    print(".");
    print_u32(rtc_bcd_to_u32(raw[RTC_REG_MONTH] & 0x1Fu));
    print(".");
    print_u32(2000u + rtc_bcd_to_u32(raw[RTC_REG_YEAR]));
    print(" wday=");
    print_u32((uint32_t)(raw[RTC_REG_WKDAY] & 0x07u));
    print(" st=");
    print_u32((uint32_t)((raw[RTC_REG_SEC] >> 7) & 1u));
    print(" oscrun=");
    print_u32((uint32_t)((raw[RTC_REG_WKDAY] >> 5) & 1u));
    print(" pwr=");
    print_u32((uint32_t)((raw[RTC_REG_WKDAY] >> 4) & 1u));
    print(" vbat=");
    print_u32((uint32_t)((raw[RTC_REG_WKDAY] >> 3) & 1u));
    print("\n");
}

void probe_main(void)
{
    uint8_t before[7];
    uint8_t after[7];
    uint8_t set[7];
    int rc;

    print("PROBE rtc\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = rtc_read(before);
    if (rc != I2C1_OK) {
        print("RTC read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }
    print_time("RTC before", before);

    if (rtc_is_running(before)) {
        print("RTC already running; time preserved\n");
    } else {
        set[RTC_REG_SEC] = rtc_u32_to_bcd(0u);
        set[RTC_REG_MIN] = rtc_u32_to_bcd(0u);
        set[RTC_REG_HOUR] = rtc_u32_to_bcd(12u);
        /* 2026-10-30, Friday; сохранить VBATEN как было. */
        set[RTC_REG_WKDAY] = (uint8_t)(0x05u |
            (before[RTC_REG_WKDAY] & RTC_WKDAY_VBATEN));
        set[RTC_REG_DATE] = rtc_u32_to_bcd(30u);
        set[RTC_REG_MONTH] = rtc_u32_to_bcd(10u);
        set[RTC_REG_YEAR] = rtc_u32_to_bcd(26u);

        rc = rtc_start(set);
        print("RTC start=");
        print_u32((uint32_t)rc);
        print("\n");
        /* Даже при таймауте OSCRUN проверяем фактическое состояние:
         * осциллятор может подниматься дольше, чем ждёт драйвер. */
    }

    delay_ms(1100u);
    rc = rtc_read(after);
    if (rc != I2C1_OK) {
        print("RTC read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }
    print_time("RTC after", after);

    if (rtc_is_running(after)) {
        print("RTC running OK\n");
    } else {
        print("RTC running FAIL\n");
    }

    trace_event(TRACE_I2C, (uint32_t)rtc_is_running(after),
                (uint32_t)after[RTC_REG_SEC]);
}
