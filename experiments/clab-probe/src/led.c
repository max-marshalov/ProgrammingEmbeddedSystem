/*
 * led.c — управление светодиодами и трассировка состояний.
 *
 * Распиновка LED1/LED2/LED3 = PD13/PD14/PD15 взята из эталонного
 * проекта (Core/Src/gpio.c). HAL не используется: три регистра
 * GPIOD_MODER, GPIOD_BSRR и GPIOD_ODR — это весь необходимый минимум.
 *
 * Запись состояния в трассу здесь, а не в пробах, потому что так
 * устроен эталон: main.c вызывает HAL_GPIO_TogglePin, затем
 * SDK_TRACE_Timestamp(LED1, HAL_GPIO_ReadPin(...)). Сделано так же,
 * чтобы проверка H9 сравнивала одну и ту же логику.
 */

#include "board.h"
#include "clab_trace.h"
#include "stdlib.h"

/* MODER: два бита на пин, 01 = выход. */
static uint32_t pin_mode_bits(uint32_t pin)
{
    return 1u << (pin * 2u);
}

void led_init(void)
{
    RCC_AHB1ENR |= RCC_AHB1ENR_GPIODEN;

    GPIOD_MODER |= pin_mode_bits(LED1_PIN) | pin_mode_bits(LED2_PIN) | pin_mode_bits(LED3_PIN);
    /* Push-pull: запрещаем открытый сток (OTYPER = 0) и подтяжки (PUPDR = 0). */
    GPIOD_OTYPER &= ~(pin_mode_bits(LED1_PIN) | pin_mode_bits(LED2_PIN) | pin_mode_bits(LED3_PIN));
    GPIOD_PUPDR &= ~(pin_mode_bits(LED1_PIN) | pin_mode_bits(LED2_PIN) | pin_mode_bits(LED3_PIN));

    /* Гасим все три перед стартом, чтобы первое событие трассы
     * не совпало с уже горящим светодиодом. */
    GPIOD_BSRR = (1u << (LED1_PIN + 16u)) | (1u << (LED2_PIN + 16u)) | (1u << (LED3_PIN + 16u));
}

void led(uint32_t id, int on)
{
    uint32_t pin;
    uint32_t event;

    if (id < 1u || id > 3u) {
        return;
    }
    pin = (id == 1u) ? LED1_PIN : (id == 2u) ? LED2_PIN : LED3_PIN;
    event = (id == 1u) ? TRACE_LED1 : (id == 2u) ? TRACE_LED2 : TRACE_LED3;

    /*
     * BSRR: младшие 16 бит устанавливают, старшие 16 сбрасывают.
     * Одна запись вместо чтения-модификации-записи — на стенде
     * это заметно быстрее и не требует чтения ODR.
     */
    if (on) {
        GPIOD_BSRR = 1u << pin;
    } else {
        GPIOD_BSRR = 1u << (pin + 16u);
    }

    /* Состояние читаем из IDR, а не из переданного аргумента —
     * так же, как эталон читает HAL_GPIO_ReadPin. */
    SDK_TRACE_Timestamp((uint8_t)event, (uint8_t)((GPIOD_IDR >> pin) & 1u));
}