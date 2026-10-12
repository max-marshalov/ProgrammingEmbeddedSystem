/*
 * handlers.c — обработчики исключений и прерываний.
 *
 * Здесь два разных интереса.
 *
 * Первый — требование §6.2 спецификации языка: обработчик обязан
 * очистить признак исключения. Если этого не сделать, повторное
 * вхождение в обработчик с неочищенным признаком приводит к
 * перезагрузке процессора, и диагностика теряется.
 *
 * Второй — экспериментальный. Обработчики пишут в трассу, чтобы
 * было видно, КАК именно программа остановилась: по BKPT, по
 * HardFault или по таймауту сервиса. Это и есть вариант C гипотезы H8.
 */

#include <stdint.h>

#include "board.h"
#include "clab_trace.h"

/*
 * Завершать ли трассу из обработчика исключения.
 *
 * Спецификация §6.1 требует остановиться на BKPT, но от того,
 * прочитает ли сервис cLab буферы после такой остановки, зависит
 * работоспособность всей схемы доставки результата (H8). Поэтому
 * вариант «BKPT и висяк» и вариант «BKPT с нормальным остановом»
 * проверяются по отдельности.
 *
 *   без FAULT_STOP  — обработчик пишет событие и зависает
 *   с   FAULT_STOP  — обработчик пишет событие и вызывает
 *                     SDK_TRACE_Stop: сумма считается,
 *                     процессор сбрасывается штатно
 */
#ifdef FAULT_STOP
#define FAULT_STOPS_TRACE 1
#endif

#define SCB_SHCSR (*(volatile uint32_t *)0xE000ED24u)
#define SCB_CFSR (*(volatile uint32_t *)0xE000ED28u)
#define SCB_HFSR (*(volatile uint32_t *)0xE000ED2Cu)
#define SCB_MMFAR (*(volatile uint32_t *)0xE000ED34u)
#define SCB_BFAR (*(volatile uint32_t *)0xE000ED38u)

/* Причины, по которым программа могла остановиться.
 * Значения обязаны быть в пределах u8, потому что событие трассы
 * кодируется одним байтом value. */
#define FAULT_NONE 0u
#define FAULT_HARDFAULT 1u
#define FAULT_MEMMANAGE 2u
#define FAULT_BUSFAULT 3u
#define FAULT_USAGEFAULT 4u
#define FAULT_UNEXPECTED_IRQ 5u

/* Причина последнего исключения, для чтения пробами и gdb. */
volatile uint32_t g_fault_reason;
volatile uint32_t g_fault_cfsr;
volatile uint32_t g_fault_hfsr;
volatile uint32_t g_fault_bfar;

/*
 * Гасит признак активного исключения. Без этого повторный вход
 * в обработчик перезагружает процессор.
 */
void board_clear_fault_flags(void)
{
    SCB_SHCSR = SCB_SHCSR; /* запись нуля в активные биты сбрасывает их */
    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");
}

static void record_fault(uint32_t reason)
{
    g_fault_reason = reason;
    g_fault_cfsr = SCB_CFSR;
    g_fault_hfsr = SCB_HFSR;
    g_fault_bfar = SCB_BFAR;

    /*
     * Пишем событие P0 с причиной, чтобы эксперимент был виден
     * в Event chart. Если трасса ещё не инициализирована
     * (исключение случилось в стартапе), запись в пустой буфер
     * безвредна — размер трассы при этом остаётся нулевым.
     */
    if (trace_log_count() > 0u) {
        SDK_TRACE_Timestamp(TRACE_P0, (uint8_t)reason);
    }

    board_clear_fault_flags();

#ifdef FAULT_STOPS_TRACE
    /*
     * Обработчик не возвращается. До этого места управление
     * не дойдёт: SDK_TRACE_Stop делает VECTRESET.
     * Если VECTRESET по какой-то причине не сработал, нужен
     * запасной висяк — иначе управление выйдет из обработчика
     * и выполнение уйдёт дальше по вектору, очистив признак
     * исключения, что приведёт к потере диагностики.
     */
    SDK_TRACE_Stop();
    for (;;) {
    }
#endif
}

void Default_Handler(void)
{
    record_fault(FAULT_UNEXPECTED_IRQ);
    for (;;) {
    }
}

void NMI_Handler(void)
{
    record_fault(FAULT_UNEXPECTED_IRQ);
    for (;;) {
    }
}

void HardFault_Handler(void)
{
    record_fault(FAULT_HARDFAULT);
    for (;;) {
    }
}

void MemManage_Handler(void)
{
    record_fault(FAULT_MEMMANAGE);
    for (;;) {
    }
}

void BusFault_Handler(void)
{
    record_fault(FAULT_BUSFAULT);
    for (;;) {
    }
}

void UsageFault_Handler(void)
{
    record_fault(FAULT_USAGEFAULT);
    for (;;) {
    }
}

void SVC_Handler(void)
{
    /* Не используется: нет ни @irq_disable, ни software-прерываний. */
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