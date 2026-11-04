/*
 * 13_critical_time.c — что происходит с SysTick и delay_ms, пока
 * прерывания замаскированы.
 *
 * board_init оставляет SysTick в free-run (0xFFFFFF тактов, ~99.8 мс
 * при 168 МГц). Здесь намеренно включается период 1 мс, чтобы считать
 * потерянные тики. DWT идёт всегда и служит независимым таймером.
 */

#include "board.h"
#include "clock.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

static void systick_1ms(void)
{
    SYST_CSR = 0u;
    SYST_RVR = (clock_hz() / 1000u) - 1u;
    SYST_CVR = 0u;
    SYST_CSR = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE | SYST_CSR_TICKINT;
}

static void systick_restore_free_run(void)
{
    SYST_CSR = 0u;
    SYST_RVR = 0x00FFFFFFu;
    SYST_CVR = 0u;
    SYST_CSR = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE | SYST_CSR_TICKINT;
}

static void wait_ms(uint32_t ms)
{
    uint32_t cycles = (clock_hz() / 1000u) * ms;
    uint32_t start = board_cycles();
    while ((uint32_t)(board_cycles() - start) < cycles) {
    }
}

void probe_main(void)
{
    print("PROBE critical_time\n");
    systick_1ms();

    /* База: 100 мс без маски. */
    g_systick_ticks = 0u;
    uint32_t t0 = board_cycles();
    wait_ms(100u);
    uint32_t base_cycles = board_cycles() - t0;
    uint32_t base_ticks = g_systick_ticks;
    print("TIME base cycles=");
    print_u32(base_cycles);
    print(" ticks=");
    print_u32(base_ticks);
    print("\n");

    /* Маска 23 мс внутри 100 мс: ожидается ~78 тиков, потеря ~22. */
    g_systick_ticks = 0u;
    uint32_t s23 = critical_enter();
    uint32_t t23 = board_cycles();
    wait_ms(23u);
    uint32_t ticks_inside_23 = g_systick_ticks;
    uint32_t hold23 = board_cycles() - t23;
    critical_exit(s23);
    wait_ms(77u);
    uint32_t ticks_after_23 = g_systick_ticks;
    print("TIME m23 inside=");
    print_u32(ticks_inside_23);
    print(" after=");
    print_u32(ticks_after_23);
    print(" hold=");
    print_u32(hold23);
    print("\n");

    /* Маска 94 мс: после выхода успевает пройти только один pending
     * тик и несколько тиков остатка. */
    g_systick_ticks = 0u;
    uint32_t s94 = critical_enter();
    uint32_t t94 = board_cycles();
    wait_ms(94u);
    uint32_t ticks_inside_94 = g_systick_ticks;
    uint32_t hold94 = board_cycles() - t94;
    critical_exit(s94);
    wait_ms(6u);
    uint32_t ticks_after_94 = g_systick_ticks;
    print("TIME m94 inside=");
    print_u32(ticks_inside_94);
    print(" after=");
    print_u32(ticks_after_94);
    print(" hold=");
    print_u32(hold94);
    print("\n");

    /* delay_ms опирается на COUNTFLAG, а не на счётчик прерываний:
     * он должен отработать и при PRIMASK=1. */
    g_systick_ticks = 0u;
    uint32_t sd = critical_enter();
    uint32_t td = board_cycles();
    delay_ms(50u);
    uint32_t delay_cycles = board_cycles() - td;
    uint32_t delay_ticks_inside = g_systick_ticks;
    critical_exit(sd);
    print("TIME delay50 cycles=");
    print_u32(delay_cycles);
    print(" ticks_inside=");
    print_u32(delay_ticks_inside);
    print("\n");

    systick_restore_free_run();

    trace_event(TRACE_CRITICAL, base_ticks, ticks_after_23);
    trace_event(TRACE_CRITICAL, ticks_after_94, delay_cycles);
}
