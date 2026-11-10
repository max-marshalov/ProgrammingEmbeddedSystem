#include <stdint.h>
#include <stdlib.h>

/* A deterministic register model, not a model of STM32 peripheral timing. */
static int scenario, pending, transfers, cs_active, cs_assertions, cs_releases;
static int gpio_clock, spi_clock, cs_primed, gpio_mode, alternate, spi_configured;
static uint32_t led_code;
static const uint8_t tx_expected[] = {0x9f, 0, 0, 0};
static const uint8_t rx_good[] = {0, 0xef, 0x40, 0x18};

uint32_t mock_read32(uintptr_t address) {
    if (address == 0x40023808u) return scenario == 6 ? 4 : 0;
    if (address != 0x40013008u) return 0;
    if (scenario == 2) return 0; /* TXE never sets */
    if (scenario == 4 && transfers) return 0x40; /* OVR */
    return 2u | ((pending && scenario != 3) ? 1u : 0u) | (scenario == 5 ? 0x80u : 0u);
}

uint8_t mock_read8(uintptr_t address) {
    if (address != 0x4001300cu || !pending || transfers < 1 || transfers > 4) exit(91);
    pending = 0;
    if (scenario == 1 && transfers == 4) return 0x19;
    return rx_good[transfers - 1];
}

void mock_write8(uint8_t value, uintptr_t address) {
    if (address != 0x4001300cu || !cs_active || pending || transfers >= 4 || value != tx_expected[transfers]) exit(92);
    ++transfers;
    pending = 1;
}

void mock_write32(uint32_t value, uintptr_t address) {
    if (address == 0x40023830u && (value & 9u) == 9u) gpio_clock = 1;
    if (address == 0x40023844u && (value & 0x1000u)) spi_clock = 1;
    if (address == 0x40020000u && (value & 0xff00u) == 0xa900u && cs_primed) gpio_mode = 1;
    if (address == 0x40020020u && (value & 0xfff00000u) == 0x55500000u) alternate = 1;
    if (address == 0x40013000u && value == 0x35cu) spi_configured = 1;
    if (address == 0x40020018u) {
        if (value == 0x00100000u) {
            if (cs_active || !gpio_clock || !spi_clock || !gpio_mode || !alternate || !spi_configured) exit(93);
            cs_active = 1; ++cs_assertions;
        }
        if (value == 0x10u) { if (cs_active) ++cs_releases; cs_active = 0; cs_primed = 1; }
    }
    if (address == 0x40020c18u) led_code = (value >> 13) & 7u;
}

void mock_barrier(void) {}
void __luch_runtime_error(uint32_t code) { (void)code; exit(99); }
void luch_main(void);

int main(int argc, char **argv) {
    if (argc != 2) return 94;
    scenario = atoi(argv[1]);
    luch_main();
    const uint32_t expected[] = {1, 5, 2, 3, 4, 6, 7};
    if (scenario < 0 || scenario > 6 || led_code != expected[scenario] || cs_active) return 95;
    if (scenario == 6) return cs_assertions == 0 ? 0 : 96;
    if (cs_assertions != 1 || cs_releases != 1) return 97;
    if ((scenario == 0 || scenario == 1 || scenario == 5) && transfers != 4) return 98;
    return 0;
}
