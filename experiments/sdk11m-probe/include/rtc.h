#ifndef RTC_H
#define RTC_H

#include <stdint.h>

#define RTC_ADDR 0x6Fu

#define RTC_REG_SEC 0x00u
#define RTC_REG_MIN 0x01u
#define RTC_REG_HOUR 0x02u
#define RTC_REG_WKDAY 0x03u
#define RTC_REG_DATE 0x04u
#define RTC_REG_MONTH 0x05u
#define RTC_REG_YEAR 0x06u
#define RTC_REG_CONTROL 0x07u

#define RTC_SEC_ST 0x80u
#define RTC_WKDAY_OSCRUN 0x20u
#define RTC_WKDAY_PWRFAIL 0x10u
#define RTC_WKDAY_VBATEN 0x08u

uint32_t rtc_bcd_to_u32(uint8_t v);
uint8_t rtc_u32_to_bcd(uint32_t v);
int rtc_read(uint8_t raw[7]);
int rtc_write(const uint8_t raw[7]);
int rtc_is_running(const uint8_t raw[7]);
int rtc_start(const uint8_t raw[7]);

#endif
