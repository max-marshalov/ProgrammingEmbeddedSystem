/*
 * 09_flash_info.c — минимальная standalone-прошивка для проверки
 * flash-профиля: инициализировать OLED и оставить на экране
 * статичную информацию о сборке.
 *
 * Никаких тестовых шаблонов и быстрых режимов: только 100 кГц,
 * один полный кадр, затем heartbeat LED1. Так меньше трафика по I2C
 * и меньше нагрузка на питание во время первой flash-прошивки.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "oled.h"
#include "stdlib.h"

static const char *reset_cause(uint32_t csr)
{
    if ((csr & RCC_CSR_PORRSTF) != 0u) {
        return "POR";
    }
    if ((csr & RCC_CSR_PINRSTF) != 0u) {
        return "NRST";
    }
    if ((csr & RCC_CSR_SFTRSTF) != 0u) {
        return "SW";
    }
    if ((csr & RCC_CSR_IWDGRSTF) != 0u) {
        return "IWDG";
    }
    if ((csr & RCC_CSR_WWDGRSTF) != 0u) {
        return "WWDG";
    }
    if ((csr & RCC_CSR_LPWRRSTF) != 0u) {
        return "LOWPWR";
    }
    if ((csr & RCC_CSR_BORRSTF) != 0u) {
        return "BOR";
    }
    return "UNKNOWN";
}

static void fail_loop(uint32_t code) __attribute__((noreturn));

static void fail_loop(uint32_t code)
{
    print("FLASH_INFO FAIL code=");
    print_u32(code);
    print("\n");

    for (;;) {
        led(1, 1);
        delay_ms(120u);
        led(1, 0);
        delay_ms(880u);
    }
}

void probe_main(void)
{
    uint32_t csr = RCC_CSR;
    const char *cause = reset_cause(csr);
    int rc;

    print("FLASH_INFO start\n");
    print("FLASH_INFO reset=");
    print(cause);
    print(" csr=0x");
    print_hex(csr);
    print("\n");

    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("FLASH_INFO i2c_init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        fail_loop(1u);
    }

    rc = oled_init();
    print("FLASH_INFO oled_init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        fail_loop(2u);
    }

    oled_clear();
    oled_text(0u, 0u, "LUCH FLASH");
    oled_text(0u, 16u, (clock_hz() == 168000000u) ? "F427 168 MHZ"
                                                   : "CLOCK FALLBACK");
    oled_text(0u, 32u, "FLASH PROFILE");
    oled_text(0u, 48u, "RESET ");
    oled_text(42u, 48u, cause);

    rc = oled_flush();
    print("FLASH_INFO oled_flush=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        fail_loop(3u);
    }

    print("FLASH_INFO ready hz=");
    print_u32(clock_hz());
    print(" apb1=");
    print_u32(clock_apb1_hz());
    print("\n");

    for (;;) {
        led(1, 1);
        delay_ms(500u);
        led(1, 0);
        delay_ms(500u);
    }
}
