/*
 * main.c — общая обвязка standalone-пробы.
 *
 * Порядок: LED, UART6 (уже на фактической APB2), trace, печать
 * заголовка, probe_main, фиксация DONE и парковка. Парковка нужна
 * не только отладчику: host-runner ставит breakpoint на hw_park и
 * после него вычитывает CCM, не полагаясь на reset.
 */

#include "board.h"
#include "clock.h"
#include "faults.h"
#include "stdlib.h"
#include "trace.h"
#include "uart6.h"

#ifndef PROFILE_NAME
#define PROFILE_NAME "unknown"
#endif
#ifndef CLOCK_NAME
#define CLOCK_NAME "unknown"
#endif
#ifndef PROBE_NAME
#define PROBE_NAME "unknown"
#endif

extern void probe_main(void);

static void hw_finish(int code) __attribute__((noreturn));

static void hw_finish(int code)
{
    print("DONE code=");
    print_u32((uint32_t)code);
    print("\n");
    uart_flush();

    trace_event(TRACE_DONE, (uint32_t)code, trace_count());
    trace_finish();
    hw_park();
}

int main(void)
{
    led_init();
    uart_init(clock_apb2_hz(), 115200u);
    trace_init();

    print("BOOT profile=" PROFILE_NAME " clock=" CLOCK_NAME
          " probe=" PROBE_NAME "\n");
    print("BOOT hz=");
    print_u32(clock_hz());
    print(" apb1=");
    print_u32(clock_apb1_hz());
    print(" apb2=");
    print_u32(clock_apb2_hz());
    print(" fallback=");
    print_u32(g_clock_fallback);
    print("\n");

    trace_event(TRACE_BOOT, clock_hz(), g_clock_fallback);

    probe_main();
    hw_finish(0);
}
