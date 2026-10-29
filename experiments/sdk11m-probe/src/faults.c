/*
 * faults.c — единая точка языковых ошибок и аппаратных исключений.
 *
 * Языковая ошибка: код уже лежит в R0 на входе __luch_trap. Он
 * сохраняется в luch_error_code (durable, переживает BKPT), печатается
 * в UART, пишется в trace и только потом выполняется BKPT. Без
 * отладчика BKPT эскалируется в HardFault с HFSR.FORCED=1; обработчик
 * видит ненулевой luch_error_code и не путает это с аппаратной ошибкой.
 */

#include "board.h"
#include "faults.h"
#include "stdlib.h"
#include "trace.h"

volatile uint32_t luch_error_code;

__attribute__((noinline)) void hw_park(void)
{
    for (;;) {
        __asm__ volatile("nop");
    }
}

static void report(const char *kind)
{
    uint32_t cfsr = SCB_CFSR;
    uint32_t hfsr = SCB_HFSR;
    uint32_t bfar = SCB_BFAR;
    uint32_t mmfar = SCB_MMFAR;

    print(kind);
    print(" code=");
    print_u32(luch_error_code);
    print(" cfsr=");
    print_hex(cfsr);
    print(" hfsr=");
    print_hex(hfsr);
    print(" bfar=");
    print_hex(bfar);
    print(" mmfar=");
    print_hex(mmfar);
    print("\n");

    trace_event(TRACE_ERROR, luch_error_code, cfsr);
    trace_finish();
    board_clear_fault_flags();
    hw_park();
}

void __luch_trap(uint32_t code)
{
    luch_error_code = code;
    print("LANG_ERROR code=");
    print_u32(code);
    print("\n");
    trace_event(TRACE_ERROR, code, 0x4C455252u); /* "LERR" */
    trace_finish();

    /* R0 = код и в момент BKPT, а не только в luch_error_code:
     * контракт R16 говорит «код в регистре», и stacked R0 остаётся
     * виден отладчику даже после того, как print/trace испортили
     * рабочие регистры. */
    __asm__ volatile("mov r0, %0\n\tbkpt #0" : : "r"(code) : "r0", "memory");
    hw_park();
}

void NMI_Handler(void)
{
    report("FAULT NMI");
}

void HardFault_Handler(void)
{
    report(luch_error_code != 0u ? "LANG_ERROR" : "FAULT HARDFAULT");
}

void MemManage_Handler(void)
{
    report("FAULT MEMMANAGE");
}

void BusFault_Handler(void)
{
    report("FAULT BUSFAULT");
}

void UsageFault_Handler(void)
{
    report("FAULT USAGEFAULT");
}

void SVC_Handler(void)
{
}

void DebugMon_Handler(void)
{
}

void PendSV_Handler(void)
{
}

void SysTick_Handler(void)
{
    g_systick_ticks++;
}

void Default_Handler(void)
{
    report("FAULT DEFAULT");
}

/* Слабая заглушка: конкретная проба может определить сильный
 * обработчик EXTI15_10 и проверить путь NVIC -> вектор -> ISR. */
__attribute__((weak)) void EXTI15_10_IRQHandler(void)
{
    Default_Handler();
}
