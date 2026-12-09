/* STM32F407, reset clock HSI 16 MHz. Cortex-M and probe-side interfaces. */
#include <stdint.h>

#define REG(addr) (*(volatile uint32_t *)(addr))
#define SYST_CSR REG(0xE000E010)
#define DWT_CTRL REG(0xE0001000)
#define ITM_STIM0 REG(0xE0000000)
#define ITM_TER REG(0xE0000E00)
#define ITM_TCR REG(0xE0000E80)

extern void luch_main(void), luch_demo_ready(void), luch_producer(void), luch_display(void);
extern void luch_register_stack(uint32_t, uintptr_t, uintptr_t);
extern uint32_t luch_sample_number(void), luch_fault_requested(void);
extern void run_on_stack(void *top, void (*task)(void));

/* OpenOCD scans SRAM for the SEGGER RTT header. The host owns rd;
 * the single producer owns wr. Leave one byte empty to distinguish full. */
struct rtt_up {
    const char *name;
    uint8_t *buffer;
    uint32_t size;
    volatile uint32_t wr, rd;
    uint32_t flags;
};
static uint8_t rtt_bytes[256];
static volatile uint32_t periods;

/* The F407 vector table exports SysTick as IRQ slot 15. Exception entry
 * and return also provide periodic hardware packets for the SWV decoder. */
void __luch_irq_15(void) { ++periods; }

static struct {
    char id[16];
    int32_t up_count, down_count;
    struct rtt_up up;
} rtt = { "SEGGER RTT", 1, 0, { "Terminal", rtt_bytes, sizeof(rtt_bytes), 0, 0, 0 } };
_Static_assert(sizeof(rtt) == 48, "32-bit RTT control block layout");

static void publish(uint32_t sample) {
    static unsigned visits; /* static local for DWARF inspection */
    ++visits;
    static const char digits[] = "0123456789ABCDEF";
    char line[] = "tick=00000000\n";
    for (unsigned i = 0; i < 8; ++i)
        line[12-i] = digits[(sample >> (4*i)) & 15];
    uint32_t w = rtt.up.wr;
    uint32_t free_bytes = (rtt.up.rd - w - 1) & 255;
    if (free_bytes >= sizeof(line)-1) {
        for (unsigned i = 0; i < sizeof(line)-1; ++i) {
            rtt_bytes[w] = line[i];
            w = (w + 1) & 255;
        }
        __asm volatile ("dmb" ::: "memory");
        rtt.up.wr = w;
    }
    if ((ITM_TCR & 1) && (ITM_TER & 1) && (ITM_STIM0 & 1))
        ITM_STIM0 = sample;
}

static void init_board(void) {
    REG(0x40023830) |= (1u << 3) | (1u << 1);  /* GPIOD and GPIOB clocks */
    (void)REG(0x40023830);
    REG(0x40020C00) = (REG(0x40020C00) & 0x00ffffff) | 0x55000000;
    REG(0x40020420) &= ~(15u << 12);          /* PB3 AFRL = AF0 */
    REG(0x40020408) |= 3u << 6;                /* PB3 OSPEEDR */
    REG(0x40020400) = (REG(0x40020400) & ~(3u << 6)) | (2u << 6);
    REG(0xE0042004) = (REG(0xE0042004) & ~(3u << 6)) | (1u << 5); /* async trace */
    REG(0xE000EDFC) |= 1u << 24;              /* DEMCR.TRCENA */
    REG(0xE0040010) = 7;                     /* TPIU ACPR: 16 MHz / 8 */
    REG(0xE00400F0) = 2;                     /* NRZ */
    REG(0xE0040304) = 0x100;                 /* no continuous formatting */
    REG(0xE0000FB0) = 0xC5ACCE55;            /* ITM unlock */
    /* EXCTRCENA, SYNCTAP = CYCCNT[24], CYCCNTENA. A late SWO client needs periodic ITM sync. */
    DWT_CTRL = (DWT_CTRL & ~(3u << 10)) | (1u << 16) | (1u << 10) | 1u;
    ITM_TCR = (1u << 16) | (1u << 4) | (1u << 3) | (1u << 2) | 1; /* trace ID, SWO, DWT, sync, ITM */
    ITM_TER |= 1;
    SYST_CSR = 0;
    REG(0xE000E014) = 4000000 - 1;           /* 250 ms, processor clock */
    REG(0xE000E018) = 0;
}

/* Fixed-priority cooperative dispatch. Both jobs are released once per
 * period; the higher-priority producer runs first. No suspended frames. */
static _Alignas(8) uint32_t stacks[2][512];
unsigned long long wide_counter = UINT64_C(0x0020000000000000);

void demo_dispatch(void) {
    init_board();
    luch_main();
    for (unsigned i = 0; i < 2; ++i)
        luch_register_stack(i+1, (uintptr_t)stacks[i], (uintptr_t)(stacks[i]+512));
    luch_demo_ready();
    uint32_t last = periods;
    SYST_CSR = 7;                             /* CPU clock, IRQ, enable */
    for (;;) {
        while (periods == last) { }
        last = periods;
        run_on_stack(stacks[0]+512, luch_producer);
        run_on_stack(stacks[1]+512, luch_display);
        ++wide_counter;
        publish(luch_sample_number());
        if (luch_fault_requested() == 1) {
            __asm volatile ("udf #0");  /* opt-in UsageFault escalates to HardFault */
        }
    }
}
