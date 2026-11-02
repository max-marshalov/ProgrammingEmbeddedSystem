/*
 * 19_rtc_drift.c — измерение хода MCP79411 за 120 секунд.
 *
 * Секундный регистр читается каждую миллисекунду. В момент смены
 * секунды записывается разница DWT_CYCCNT с предыдущей сменой.
 * Хост суммирует интервалы и сравнивает средний период с clock_hz().
 *
 * Такой метод даёт оценку дрейфа порядка десятков ppm за 2 минуты,
 * тогда как сравнение только по целым секундам на этом интервале
 * имеет разрешение около ±4000 ppm.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "rtc.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

#define DRIFT_SAMPLES 120u
#define DRIFT_POLL_MS 1u
#define DRIFT_TIMEOUT_MS 2500u

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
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

void probe_main(void)
{
    uint8_t raw[7];
    uint8_t previous_sec;
    uint32_t previous_cycles;
    uint32_t intervals = 0u;
    uint32_t idle_ms = 0u;
    int first = 1;
    int rc;

    print("PROBE rtc_drift\n");
    rc = i2c1_init(clock_apb1_hz(), 400000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print(" hz=");
    print_u32(i2c1_speed_hz());
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = ensure_running(raw);
    if (rc != I2C1_OK) {
        print("RTC read_err=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }

    previous_sec = (uint8_t)(raw[RTC_REG_SEC] & 0x7Fu);
    previous_cycles = DWT_CYCCNT;
    print("DRIFT start hz=");
    print_u32(clock_hz());
    print(" sec=");
    print_byte(previous_sec);
    print("\n");

    while (intervals < DRIFT_SAMPLES) {
        delay_ms(DRIFT_POLL_MS);
        idle_ms += DRIFT_POLL_MS;
        rc = rtc_read(raw);
        if (rc != I2C1_OK) {
            print("DRIFT read_err=");
            print_u32((uint32_t)rc);
            print("\n");
            return;
        }

        uint8_t sec = (uint8_t)(raw[RTC_REG_SEC] & 0x7Fu);
        if (sec == previous_sec) {
            if (idle_ms >= DRIFT_TIMEOUT_MS) {
                print("DRIFT timeout sec=");
                print_byte(previous_sec);
                print("\n");
                return;
            }
            continue;
        }

        uint32_t now = DWT_CYCCNT;
        uint32_t delta = now - previous_cycles;
        previous_cycles = now;
        previous_sec = sec;
        idle_ms = 0u;

        if (first) {
            first = 0;
            print("DRIFT first sec=");
            print_byte(sec);
            print("\n");
            continue;
        }

        print("DRIFT seq=");
        print_u32(intervals);
        print(" delta=");
        print_u32(delta);
        print(" sec=");
        print_byte(sec);
        print("\n");
        intervals++;
    }

    print("DRIFT done samples=");
    print_u32(intervals);
    print("\n");
    trace_event(TRACE_I2C, 0xD21Fu, intervals);
}
