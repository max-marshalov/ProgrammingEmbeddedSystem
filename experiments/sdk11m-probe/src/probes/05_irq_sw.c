/*
 * 05_irq_sw.c — путь NVIC -> вектор -> ISR без физического нажатия.
 *
 * EXTI15 (PC15, кнопка) настраивается на оба фронта, затем
 * программно взводится через EXTI_SWIER. Это проверяет не кнопку,
 * а именно таблицу векторов, NVIC и обработчик; состояние кнопки
 * печатается отдельно, чтобы проверить её при живом нажатии.
 */

#include "board.h"
#include "stdlib.h"
#include "trace.h"

static volatile uint32_t g_exti_count;

void EXTI15_10_IRQHandler(void)
{
    if ((EXTI_PR & (1u << BUTTON_PIN)) != 0u) {
        EXTI_PR = 1u << BUTTON_PIN;
        g_exti_count++;
    }
}

void probe_main(void)
{
    print("PROBE irq_sw\n");

    RCC_APB2ENR |= RCC_APB2ENR_SYSCFGEN;

    /* PC15 — вход с pull-up. */
    GPIOC_MODER &= ~(3u << (BUTTON_PIN * 2u));
    GPIOC_PUPDR = (GPIOC_PUPDR & ~(3u << (BUTTON_PIN * 2u))) |
                  (1u << (BUTTON_PIN * 2u));

    /* EXTI15 <- port C. */
    SYSCFG_EXTICR4 = (SYSCFG_EXTICR4 & ~(0xFu << 12)) | (0x2u << 12);

    EXTI_IMR |= 1u << BUTTON_PIN;
    EXTI_RTSR |= 1u << BUTTON_PIN;
    EXTI_FTSR |= 1u << BUTTON_PIN;
    EXTI_PR = 1u << BUTTON_PIN;

    /* IRQ40: NVIC_ISER1 bit 8, приоритет 0x80. */
    NVIC_IPR10 = (NVIC_IPR10 & ~0xFFu) | 0x80u;
    NVIC_ISER1 = 1u << (EXTI15_10_IRQN - 32u);

    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");

    print("BUTTON idr=");
    print_u32((GPIOC_IDR >> BUTTON_PIN) & 1u);
    print("\n");

    /* Программный запрос EXTI15 — эквивалент фронта. */
    EXTI_SWIER = 1u << BUTTON_PIN;
    delay_ms(20u);

    NVIC_ICER1 = 1u << (EXTI15_10_IRQN - 32u);
    EXTI_IMR &= ~(1u << BUTTON_PIN);

    print("IRQ count=");
    print_u32(g_exti_count);
    print("\n");
    trace_event(TRACE_IRQ, g_exti_count, EXTI_PR);
}
