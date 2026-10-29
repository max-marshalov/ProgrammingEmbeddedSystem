/*
 * 02_trap.c — языковая ошибка 20 (@trap) без отладчика.
 *
 * Ожидание: LANG_ERROR code=20, затем BKPT. Без подключённого gdb
 * BKPT эскалируется в HardFault с HFSR.FORCED=0x40000000; обработчик
 * видит luch_error_code=20 и печатает LANG_ERROR, а не FAULT.
 */

#include "faults.h"
#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    print("PROBE trap\n");
    trace_event(TRACE_ERROR, 20u, 0x54524150u); /* "TRAP" */

    /* Пауза нужна для сценария «без отладчика»: OpenOCD успевает
     * выполнить reset run и отключиться до BKPT. */
    delay_ms(500u);
    __luch_trap(20u);
}
