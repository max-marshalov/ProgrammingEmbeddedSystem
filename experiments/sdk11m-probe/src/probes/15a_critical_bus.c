/*
 * 15a_critical_bus.c — BusFault внутри @critical.
 *
 * Адрес 0x08200000 находится сразу за двухмегабайтным flash F427 и
 * уже проверен как точный BusFault (PRECISERR|BFARVALID). Маска
 * PRIMASK не отключает BusFault; обработчик должен напечатать CFSR,
 * HFSR и BFAR, а restore не выполняется, потому что прогон кончился.
 */

#include "board.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    print("PROBE critical_bus\n");
    print("FAULT_TEST bus addr=08200000\n");
    delay_ms(20u);

    uint32_t saved = critical_enter();
    (void)saved;

    volatile uint32_t *p = (volatile uint32_t *)0x08200000u;
    uint32_t value = *p;

    print("NO_FAULT bus value=");
    print_hex(value);
    print("\n");
    critical_exit(saved);
}
