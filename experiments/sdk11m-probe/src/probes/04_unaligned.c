/*
 * 04_unaligned.c — динамическое невыровненное обращение.
 *
 * board_init() включает CCR.UNALIGN_TRP, поэтому ldr по адресу
 * 0x20000001 обязан дать UsageFault. Ожидание: code=0,
 * CFSR.UNALIGNED, без BKPT.
 */

#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    print("PROBE unaligned\n");
    volatile uint32_t *p = (volatile uint32_t *)0x20000001u;
    volatile uint32_t v = *p;
    print("UNEXPECTED_READ v=");
    print_hex(v);
    print("\n");
    trace_event(TRACE_ERROR, 0u, 0x554e414cu); /* "UNAL" */
}
