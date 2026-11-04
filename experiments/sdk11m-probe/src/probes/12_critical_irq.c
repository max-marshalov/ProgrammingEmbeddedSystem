/*
 * 12_critical_irq.c — маскирование EXTI15 через PRIMASK.
 *
 * Проверяется: базовая задержка входа в ISR; ISR не выполняется внутри
 * @critical; вложенная секция не снимает маску; два фронта за время
 * маски схлопываются в один pending-бит EXTI.
 */

#include "board.h"
#include "clock.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

static volatile uint32_t g_irq_count;
static volatile uint32_t g_irq_cycles;

void EXTI15_10_IRQHandler(void)
{
    if ((EXTI_PR & (1u << BUTTON_PIN)) != 0u) {
        EXTI_PR = 1u << BUTTON_PIN;
        g_irq_cycles = DWT_CYCCNT;
        g_irq_count++;
    }
}

static void exti_init(void)
{
    RCC_APB2ENR |= RCC_APB2ENR_SYSCFGEN;

    GPIOC_MODER &= ~(3u << (BUTTON_PIN * 2u));
    GPIOC_PUPDR = (GPIOC_PUPDR & ~(3u << (BUTTON_PIN * 2u))) |
                  (1u << (BUTTON_PIN * 2u));

    SYSCFG_EXTICR4 = (SYSCFG_EXTICR4 & ~(0xFu << 12)) | (0x2u << 12);

    EXTI_IMR |= 1u << BUTTON_PIN;
    EXTI_RTSR |= 1u << BUTTON_PIN;
    EXTI_FTSR |= 1u << BUTTON_PIN;
    EXTI_PR = 1u << BUTTON_PIN;

    NVIC_IPR10 = (NVIC_IPR10 & ~0xFFu) | 0x80u;
    NVIC_ISER1 = 1u << (EXTI15_10_IRQN - 32u);

    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");
}

static void exti_stop(void)
{
    NVIC_ICER1 = 1u << (EXTI15_10_IRQN - 32u);
    EXTI_IMR &= ~(1u << BUTTON_PIN);
    EXTI_PR = 1u << BUTTON_PIN;
}

static uint32_t wait_until_irq(uint32_t timeout_cycles)
{
    uint32_t start = board_cycles();
    while (g_irq_count == 0u &&
           (uint32_t)(board_cycles() - start) < timeout_cycles) {
    }
    return board_cycles() - start;
}

static void spin(uint32_t cycles)
{
    uint32_t start = board_cycles();
    while ((uint32_t)(board_cycles() - start) < cycles) {
    }
}

void probe_main(void)
{
    print("PROBE critical_irq\n");
    exti_init();

    uint32_t timeout = clock_hz() / 100u; /* 10 ms */

    /* 1. Базовая задержка без маски. */
    g_irq_count = 0u;
    g_irq_cycles = 0u;
    uint32_t t0 = DWT_CYCCNT;
    EXTI_SWIER = 1u << BUTTON_PIN;
    (void)wait_until_irq(timeout);
    uint32_t base_latency = g_irq_cycles - t0;
    uint32_t base_count = g_irq_count;
    print("IRQ base count=");
    print_u32(base_count);
    print(" latency=");
    print_u32(base_latency);
    print("\n");

    /* 2. Одна секция: фронт взводится, но ISR ждёт выхода. */
    g_irq_count = 0u;
    g_irq_cycles = 0u;
    uint32_t s1 = critical_enter();
    uint32_t t1 = DWT_CYCCNT;
    EXTI_SWIER = 1u << BUTTON_PIN;
    spin(clock_hz() / 1000u); /* 1 ms */
    uint32_t masked_count = g_irq_count;
    uint32_t t_exit = DWT_CYCCNT;
    critical_exit(s1);
    uint32_t after_wait = wait_until_irq(timeout);
    uint32_t masked_latency = g_irq_cycles - t1;
    print("IRQ masked count=");
    print_u32(masked_count);
    print(" after=");
    print_u32(g_irq_count);
    print(" hold=");
    print_u32(t_exit - t1);
    print(" latency=");
    print_u32(masked_latency);
    print(" wait=");
    print_u32(after_wait);
    print("\n");

    /* 3. Вложенная секция: внутренний выход не должен снять маску. */
    g_irq_count = 0u;
    g_irq_cycles = 0u;
    uint32_t outer = critical_enter();
    uint32_t inner = critical_enter();
    EXTI_SWIER = 1u << BUTTON_PIN;
    spin(clock_hz() / 1000u);
    uint32_t nested_inside = g_irq_count;
    critical_exit(inner);
    uint32_t nested_after_inner = g_irq_count;
    critical_exit(outer);
    (void)wait_until_irq(timeout);
    print("IRQ nested inside=");
    print_u32(nested_inside);
    print(" after_inner=");
    print_u32(nested_after_inner);
    print(" after_outer=");
    print_u32(g_irq_count);
    print("\n");

    /* 4. Два фронта за время маски: EXTI хранит один pending-бит. */
    g_irq_count = 0u;
    g_irq_cycles = 0u;
    uint32_t s2 = critical_enter();
    EXTI_SWIER = 1u << BUTTON_PIN;
    EXTI_SWIER = 1u << BUTTON_PIN;
    spin(clock_hz() / 1000u);
    uint32_t collapse_inside = g_irq_count;
    critical_exit(s2);
    (void)wait_until_irq(timeout);
    print("IRQ collapse inside=");
    print_u32(collapse_inside);
    print(" after=");
    print_u32(g_irq_count);
    print("\n");

    exti_stop();

    trace_event(TRACE_CRITICAL, base_latency, masked_latency);
    trace_event(TRACE_CRITICAL, masked_count, g_irq_count);
    trace_event(TRACE_CRITICAL, nested_after_inner, collapse_inside);
}
