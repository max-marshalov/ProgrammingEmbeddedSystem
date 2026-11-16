#include <stdint.h>
#include <stdlib.h>

/* Deterministic software model, not a model of bus arbitration or timings. */
static int scenario, started, stopped, dma_clock, uart_clock, configured_uart, barrier;
static int rx_setup, tx_setup, rx_en_first, requests_enabled, tx_en_after_rx, status_read, cleared_after_stop;
static int final_rx_read, final_tx_read, final_sr_read;
static uint32_t rxcr, txcr, rxndtr, txndtr, rxpar, txpar, rxm0, txm0, rxfcr, txfcr;
static uint32_t rxflags, txflags, led_code, memory[8];

static void start_transfer(void) {
    if (!dma_clock || !uart_clock || !configured_uart || !rx_setup || !tx_setup ||
        !rx_en_first || !requests_enabled || !tx_en_after_rx || !(rxcr & 1u) || !(txcr & 1u) || !barrier ||
        rxndtr != 8 || txndtr != 8 || rxpar != 0x40011404u || txpar != 0x40011404u ||
        rxm0 != 0x2001ff00u || txm0 != 0x2001ff10u || rxfcr || txfcr ||
        memory[4] != 0xffaa5500u || memory[5] != 0x6863754cu) exit(91);
    started = 1;
    if (scenario == 1 || scenario == 15) return; /* no DMA completion */
    if (scenario == 2 || scenario == 14) { rxflags = 0x40; return; }
    if (scenario == 13) { txflags = 0x10000; return; }
    if (scenario == 3) return;
    memory[0] = memory[4];
    memory[1] = memory[5];
    if (scenario == 7) memory[1] ^= 1;
    if (scenario == 8) memory[2] ^= 1;
    rxndtr = scenario == 10 ? 1 : 0;
    txndtr = 0;
    rxflags = 0x800;
    txflags = 0x200000;
}

uint32_t mock_read32(uintptr_t address) {
    if (address >= 0x2001ff00u && address <= 0x2001ff1cu && !(address & 3))
        return memory[(address - 0x2001ff00u) / 4];
    switch (address) {
    case 0x40023808u: return scenario == 11 ? 4 : 0;
    case 0x40026400u: if (stopped) final_rx_read = 1; return rxflags;
    case 0x40026404u: if (stopped) final_tx_read = 1; return txflags;
    case 0x40026428u: return rxcr;
    case 0x400264a0u: return txcr;
    case 0x4002642cu: return rxndtr;
    case 0x400264a4u: return txndtr;
    case 0x40011400u:
        status_read = 1;
        if (stopped) final_sr_read = 1;
        if (scenario == 12 && !started) return 0x20;
        if (scenario == 3 && started && !stopped) return 0x02;
        if ((scenario == 4 || scenario == 6 || scenario == 14 || scenario == 15) && stopped)
            return scenario == 4 ? 0x60 : 0x42;
        return 0x40;
    case 0x40011404u:
        if (!status_read) exit(92);
        status_read = 0;
        return 0;
    default: return 0;
    }
}

void mock_write32(uint32_t value, uintptr_t address) {
    if (address >= 0x2001ff00u && address <= 0x2001ff1cu && !(address & 3)) {
        memory[(address - 0x2001ff00u) / 4] = value;
        barrier = 0;
        return;
    }
    switch (address) {
    case 0x40023830u: dma_clock = (value & 0x0040000cu) == 0x0040000cu; break;
    case 0x40023844u: uart_clock = (value & 0x20u) != 0; break;
    case 0x40011408u: if (value == 139) configured_uart = 1; break;
    case 0x40011414u:
        if (value == 0x40u && (rxcr & 1u) && barrier && !started) requests_enabled = 1;
        if (value == 0xc0u && !started) start_transfer();
        break;
    case 0x40026408u:
        if (value != 0xf40u) exit(93);
        if (stopped) {
            if (!final_rx_read || !final_tx_read || !final_sr_read) exit(90);
            ++cleared_after_stop;
        }
        rxflags = 0;
        break;
    case 0x4002640cu:
        if (value != 0x3d0000u) exit(93);
        if (stopped) {
            if (!final_rx_read || !final_tx_read || !final_sr_read) exit(90);
            ++cleared_after_stop;
        }
        txflags = 0;
        break;
    case 0x40026428u:
        rxcr = value;
        if (value == 0x0a000400u) rx_setup = 1;
        if (value == 0x0a000401u && !started && barrier) { rx_en_first = 1; barrier = 0; }
        break;
    case 0x400264a0u:
        if (scenario == 9 && started && !(value & 1u)) value |= 1u;
        txcr = value;
        if (value == 0x0a000440u) tx_setup = 1;
        if (value == 0x0a000441u && !started && requests_enabled) { tx_en_after_rx = 1; barrier = 0; }
        if (started && !(rxcr & 1u) && !(value & 1u)) {
            stopped = 1;
            if (scenario == 5) rxflags |= 0x40;
        }
        break;
    case 0x4002642cu: rxndtr = value; break;
    case 0x400264a4u: txndtr = value; break;
    case 0x40026430u: rxpar = value; break;
    case 0x400264a8u: txpar = value; break;
    case 0x40026434u: rxm0 = value; break;
    case 0x400264acu: txm0 = value; break;
    case 0x4002643cu: rxfcr = value; break;
    case 0x400264b4u: txfcr = value; break;
    case 0x40020c18u: led_code = (value >> 13) & 7u; break;
    }
}

void mock_barrier(void) { barrier = 1; }
void __luch_runtime_error(uint32_t code) { (void)code; exit(99); }
void luch_main(void);

int main(int argc, char **argv) {
    if (argc != 2) return 94;
    scenario = atoi(argv[1]);
    luch_main();
    const uint32_t codes[] = {1, 4, 2, 3, 3, 2, 3, 5, 5, 6, 2, 7, 3, 2, 2, 4};
    if (scenario < 0 || scenario > 15 || led_code != codes[scenario]) return 95;
    if (scenario != 9 && started && (!stopped || cleared_after_stop != 2)) return 96;
    if (scenario == 9 && stopped) return 97;
    if (scenario != 11 && scenario != 12 && !started) return 98;
    return 0;
}
