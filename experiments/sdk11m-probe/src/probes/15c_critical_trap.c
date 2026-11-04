/*
 * 15c_critical_trap.c — языковая ошибка (@trap, code 20) внутри
 * @critical.
 *
 * Нормального выхода из секции нет: __luch_trap — noreturn. Проверяется,
 * что код 20 доходит до R0/трассы, BKPT при отладчике останавливает
 * прогон, а без отладчика HardFault-обработчик всё равно может писать
 * в UART при PRIMASK=1.
 */

#include "board.h"
#include "critical.h"
#include "faults.h"
#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    print("PROBE critical_trap\n");
    print("FAULT_TEST trap code=20\n");
    delay_ms(20u);

    uint32_t saved = critical_enter();
    (void)saved;

    __luch_trap(20u);
}
