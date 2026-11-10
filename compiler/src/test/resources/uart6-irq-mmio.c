#include <stdint.h>
#include <stdlib.h>

/* Deterministic interleavings; not a model of USART electrical timing. */
static int scenario, masked, nvic, in_isr, pending, transfers, extra_ready, extra_injected;
static uint32_t cr1, led_code;
static const uint8_t expected[] = {0x00, 0x55, 0xaa, 0xff, 0x4c, 0x75, 0x63, 0x68};
void __luch_irq_87(void);

static uint32_t status(void) {
    uint32_t result = 0x40; /* TC */
    if (scenario != 4) result |= 0x80; /* TXE */
    if (pending && scenario != 5 && !(scenario == 7 && transfers == 8 && nvic)) result |= 0x20;
    if (scenario == 3 && pending) result |= 0x02; /* FE */
    return result;
}

uint32_t mock_read32(uintptr_t address) {
    if (address == 0x40011400u) return status();
    if (address == 0x4001140cu) return cr1;
    if (address != 0x40011404u || !pending) return 0;
    pending = 0;
    if (extra_injected) return 0x12;
    if (scenario == 1) return 0x12;
    if (transfers < 1 || transfers > 8) exit(91);
    if (transfers == 8 && scenario == 6) extra_ready = 1;
    return expected[transfers - 1];
}

void mock_write32(uint32_t value, uintptr_t address) {
    if (address == 0x4001140cu) cr1 = value;
    if (address == 0x40011404u) {
        if (pending || transfers >= 8 || value != expected[transfers]) exit(92);
        ++transfers;
        pending = 1;
    }
    if (address == 0xe000e108u && (value & 0x80)) nvic = 1;
    if (address == 0xe000e188u && (value & 0x80)) {
        if (scenario == 8 && transfers == 8 && !pending) { pending = 1; extra_injected = 1; }
        nvic = 0;
    }
    if (address == 0x40020c18u) led_code = (value >> 13) & 7u;
}

uint32_t mock_irq_save(void) { uint32_t old = (uint32_t)masked; masked = 1; return old; }
void mock_irq_restore(uint32_t old) {
    masked = (int)old;
    if (masked || in_isr || !nvic) return;
    if (scenario == 2 && transfers == 0 && !extra_injected) { pending = 1; extra_injected = 1; }
    if (scenario == 6 && extra_ready && !extra_injected) {
        pending = 1;
        extra_injected = 1;
    }
    uint32_t sr = status();
    if (((cr1 & 0x20u) && (sr & (0x20u | 0x08u))) || ((cr1 & 0x80u) && (sr & 0x80u))) {
        in_isr = 1;
        __luch_irq_87();
        in_isr = 0;
    }
}
void mock_barrier(void) {}
void __luch_runtime_error(uint32_t code) { (void)code; exit(99); }
void luch_main(void);

int main(int argc, char **argv) {
    if (argc != 2) return 94;
    scenario = atoi(argv[1]);
    luch_main();
    const uint32_t codes[] = {1, 5, 6, 4, 2, 3, 6, 1, 6};
    if (scenario < 0 || scenario > 8 || led_code != codes[scenario]) return 95;
    if (masked || nvic || (cr1 & 0xa0u)) return 96;
    if ((scenario == 0 || scenario >= 6) && transfers != 8) return 97;
    return 0;
}
