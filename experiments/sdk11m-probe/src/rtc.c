/*
 * rtc.c — минимальный доступ к MCP79411 RTCC (0x6F).
 *
 * Время хранится в BCD. Запуск осциллятора: снять ST, дождаться
 * OSCRUN=0, записать новые значения, поставить ST и дождаться
 * OSCRUN=1. Пока идёт запись, RTC не тикает.
 */

#include "board.h"
#include "i2c1.h"
#include "rtc.h"
#include "stdlib.h"

#define RTC_START_TIMEOUT_MS 1000u

uint32_t rtc_bcd_to_u32(uint8_t v)
{
    return (uint32_t)(v >> 4) * 10u + (uint32_t)(v & 0x0Fu);
}

uint8_t rtc_u32_to_bcd(uint32_t v)
{
    return (uint8_t)(((v / 10u) << 4) | (v % 10u));
}

int rtc_read(uint8_t raw[7])
{
    uint8_t reg = RTC_REG_SEC;
    return i2c1_write_read(RTC_ADDR, &reg, 1u, raw, 7u);
}

int rtc_write(const uint8_t raw[7])
{
    uint8_t buf[8];

    buf[0] = RTC_REG_SEC;
    for (uint32_t i = 0u; i < 7u; i++) {
        buf[i + 1u] = raw[i];
    }
    return i2c1_write(RTC_ADDR, buf, sizeof(buf));
}

int rtc_is_running(const uint8_t raw[7])
{
    return ((raw[RTC_REG_SEC] & RTC_SEC_ST) != 0u) &&
           ((raw[RTC_REG_WKDAY] & RTC_WKDAY_OSCRUN) != 0u);
}

static int wait_oscrun(int running)
{
    uint8_t raw[7];

    for (uint32_t i = 0u; i < RTC_START_TIMEOUT_MS; i++) {
        int rc = rtc_read(raw);
        if (rc != I2C1_OK) {
            return rc;
        }
        if (((raw[RTC_REG_WKDAY] & RTC_WKDAY_OSCRUN) != 0u) ==
            (running != 0)) {
            return I2C1_OK;
        }
        delay_ms(1u);
    }
    return I2C1_ERR_TIMEOUT;
}

int rtc_start(const uint8_t raw[7])
{
    uint8_t current[7];
    uint8_t next[7];
    int rc;

    rc = rtc_read(current);
    if (rc != I2C1_OK) {
        return rc;
    }

    if ((current[RTC_REG_SEC] & RTC_SEC_ST) != 0u) {
        current[RTC_REG_SEC] &= (uint8_t)~RTC_SEC_ST;
        rc = rtc_write(current);
        if (rc != I2C1_OK) {
            return rc;
        }
    }

    rc = wait_oscrun(0);
    if (rc != I2C1_OK) {
        return rc;
    }

    for (uint32_t i = 0u; i < 7u; i++) {
        next[i] = raw[i];
    }
    next[RTC_REG_SEC] &= (uint8_t)~RTC_SEC_ST;
    rc = rtc_write(next);
    if (rc != I2C1_OK) {
        return rc;
    }

    next[RTC_REG_SEC] |= RTC_SEC_ST;
    rc = rtc_write(next);
    if (rc != I2C1_OK) {
        return rc;
    }

    return wait_oscrun(1);
}
