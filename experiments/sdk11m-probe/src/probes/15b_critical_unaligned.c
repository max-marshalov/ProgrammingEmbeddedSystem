/*
 * 15b_critical_unaligned.c — UsageFault UNALIGNED внутри @critical.
 *
 * board_init включает CCR.UNALIGN_TRP, поэтому 32-битное чтение по
 * 0x20000001 должно дать UsageFault. Проверяется, что маска прерываний
 * не превращает его в другой класс и что обработчик успевает напечатать
 * состояние.
 */

#include "board.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    print("PROBE critical_unaligned\n");
    print("FAULT_TEST unaligned addr=20000001\n");
    delay_ms(20u);

    uint32_t saved = critical_enter();
    (void)saved;

    volatile uint32_t *p = (volatile uint32_t *)0x20000001u;
    uint32_t value = *p;

    print("NO_FAULT unaligned value=");
    print_hex(value);
    print("\n");
    critical_exit(saved);
}
