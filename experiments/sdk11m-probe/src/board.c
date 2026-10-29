/*
 * board.c — системные регистры, DWT, SysTick и светодиоды.
 *
 * Тактирование здесь не настраивается: это делает clock_init()
 * до board_init(), чтобы SysTick и delay_ms сразу считали от
 * фактической частоты.
 */

#include "board.h"
#include "clock.h"

volatile uint32_t g_systick_ticks;

void board_init(void)
{
    /* Включить конфигурируемые исключения и запретить аппаратно
     * выровненные обращения: язык требует fatal на dynamic unaligned. */
    SCB_SHCSR |= SCB_SHCSR_MEMFAULTENA | SCB_SHCSR_BUSFAULTENA |
                 SCB_SHCSR_USGFAULTENA;
    SCB_CCR |= SCB_CCR_UNALIGN_TRP;

    SYST_CSR = 0u;
    SYST_RVR = 0x00FFFFFFu;
    SYST_CVR = 0u;
    SYST_CSR = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE | SYST_CSR_TICKINT;

    board_dwt_enable();
    board_dwt_reset();
}

void board_dwt_enable(void)
{
    DEMCR |= DEMCR_TRCENA;
    DWT_CTRL |= DWT_CTRL_CYCCNTENA;
}

void board_dwt_reset(void)
{
    DWT_CYCCNT = 0u;
}

void board_dwt_disable(void)
{
    DWT_CTRL &= ~DWT_CTRL_CYCCNTENA;
}

uint32_t board_cycles(void)
{
    return DWT_CYCCNT;
}

uint32_t board_micros(void)
{
    uint32_t hz = clock_hz();
    if (hz == 0u) {
        return 0u;
    }
    return DWT_CYCCNT / (hz / 1000000u);
}

void board_clear_fault_flags(void)
{
    SCB_CFSR = SCB_CFSR;
    SCB_HFSR = SCB_HFSR;
    SCB_SHCSR = SCB_SHCSR;
    __asm__ volatile("dsb" ::: "memory");
    __asm__ volatile("isb" ::: "memory");
}

void board_system_reset(void)
{
    __asm__ volatile("dsb" ::: "memory");
    SCB_AIRCR = SCB_AIRCR_VECTRESET;
    __asm__ volatile("dsb" ::: "memory");
    for (volatile int i = 0; i < 8; i++) {
    }
}

void led_init(void)
{
    RCC_AHB1ENR |= RCC_AHB1ENR_GPIODEN;

    uint32_t mask = (3u << (LED1_PIN * 2u)) |
                    (3u << (LED2_PIN * 2u)) |
                    (3u << (LED3_PIN * 2u));
    GPIOD_MODER = (GPIOD_MODER & ~mask) | (1u << (LED1_PIN * 2u)) |
                  (1u << (LED2_PIN * 2u)) | (1u << (LED3_PIN * 2u));
    GPIOD_OTYPER &= ~((1u << LED1_PIN) | (1u << LED2_PIN) | (1u << LED3_PIN));
    GPIOD_PUPDR &= ~mask;
    GPIOD_BSRR = (1u << (LED1_PIN + 16u)) |
                 (1u << (LED2_PIN + 16u)) |
                 (1u << (LED3_PIN + 16u));
}

void led(uint32_t id, int on)
{
    uint32_t pin;

    if (id < 1u || id > 3u) {
        return;
    }
    pin = (id == 1u) ? LED1_PIN : (id == 2u) ? LED2_PIN : LED3_PIN;

    if (on) {
        GPIOD_BSRR = 1u << pin;
    } else {
        GPIOD_BSRR = 1u << (pin + 16u);
    }
}
