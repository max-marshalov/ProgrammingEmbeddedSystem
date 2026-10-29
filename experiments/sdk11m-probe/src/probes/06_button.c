/*
 * 06_button.c — физическая кнопка PC15: фронты, дребезг, удержание.
 *
 * Проба настраивает EXTI15 на оба фронта, пишет в ISR только
 * DWT-таймстамп и уровень (без UART), ждёт первое нажатие до 120 с,
 * затем собирает ещё 10 с и печатает последовательность фронтов. По
 * ней видно активный уровень, длительность дребезга и интервалы
 * удержания.
 */

#include "board.h"
#include "stdlib.h"
#include "trace.h"

#define BUTTON_EVENTS 64u
#define BUTTON_WAIT_MS 120000u
#define BUTTON_TAIL_MS 10000u

struct button_event {
    uint32_t cycles;
    uint32_t level;
};

static struct button_event g_events[BUTTON_EVENTS];
static volatile uint32_t g_event_count;

void EXTI15_10_IRQHandler(void)
{
    if ((EXTI_PR & (1u << BUTTON_PIN)) != 0u) {
        EXTI_PR = 1u << BUTTON_PIN;

        uint32_t i = g_event_count;
        if (i < BUTTON_EVENTS) {
            g_events[i].cycles = DWT_CYCCNT;
            g_events[i].level = (GPIOC_IDR >> BUTTON_PIN) & 1u;
            g_event_count = i + 1u;
        }
    }
}

void probe_main(void)
{
    print("PROBE button\n");

    RCC_APB2ENR |= RCC_APB2ENR_SYSCFGEN;

    /* PC15 — вход с pull-up; кнопка замыкает на землю. */
    GPIOC_MODER &= ~(3u << (BUTTON_PIN * 2u));
    GPIOC_PUPDR = (GPIOC_PUPDR & ~(3u << (BUTTON_PIN * 2u))) |
                  (1u << (BUTTON_PIN * 2u));

    /* EXTI15 <- port C. */
    SYSCFG_EXTICR4 = (SYSCFG_EXTICR4 & ~(0xFu << 12u)) | (0x2u << 12u);

    EXTI_IMR |= 1u << BUTTON_PIN;
    EXTI_RTSR |= 1u << BUTTON_PIN;
    EXTI_FTSR |= 1u << BUTTON_PIN;
    EXTI_PR = 1u << BUTTON_PIN;

    /* IRQ40: NVIC_ISER1 bit 8, приоритет 0x80. */
    NVIC_IPR10 = (NVIC_IPR10 & ~0xFFu) | 0x80u;
    NVIC_ISER1 = 1u << (EXTI15_10_IRQN - 32u);

    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");

    print("BUTTON idle=");
    print_u32((GPIOC_IDR >> BUTTON_PIN) & 1u);
    print(" ready\n");

    led(1u, 1);
    for (uint32_t waited = 0u;
         waited < BUTTON_WAIT_MS && g_event_count == 0u;
         waited++) {
        delay_ms(1u);
    }
    if (g_event_count != 0u) {
        /* Дать кнопке отпуститься и собрать дребезг отпускания. */
        delay_ms(BUTTON_TAIL_MS);
    }
    led(1u, 0);

    NVIC_ICER1 = 1u << (EXTI15_10_IRQN - 32u);
    EXTI_IMR &= ~(1u << BUTTON_PIN);
    EXTI_PR = 1u << BUTTON_PIN;

    uint32_t count = g_event_count;
    print("BUTTON events=");
    print_u32(count);
    print("\n");

    uint32_t prev = 0u;
    for (uint32_t i = 0u; i < count; i++) {
        uint32_t now = g_events[i].cycles;
        print("EV ");
        print_u32(i);
        print(" dt=");
        print_u32(now - prev);
        print(" level=");
        print_u32(g_events[i].level);
        print("\n");
        prev = now;
    }

    print("BUTTON final=");
    print_u32((GPIOC_IDR >> BUTTON_PIN) & 1u);
    print("\n");

    trace_event(TRACE_IRQ, count, 0x42544E31u); /* "BTN1" */
    trace_finish();
}
