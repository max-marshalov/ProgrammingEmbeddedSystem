/*
 * 03_irq_leds — прерывания и светодиоды (H2, H9).
 *
 * H2. После сброса VTOR указывает на 0x00000000, что на F407
 *     алиасится во флеш. Образ, загруженный в ОЗУ по 0x2000D000,
 *     обязан сам переставить VTOR на свою таблицу векторов —
 *     иначе SysTick и внешние прерывания уходят в мусор.
 *     Эталон это делает в SystemInit (VECT_TAB_SRAM, смещение 0xD000).
 *     Здесь это делает Reset_Handler, и проба проверяет результат.
 *
 * H9. Светодиоды LED1..LED3 = PD13/PD14/PD15. Никакого HAL: три
 *     регистра GPIO. Проба мигает всеми тремя и проверяет, что
 *     состояние читается из IDR.
 *
 * Проверка H2 сделана через два наблюдаемых признака:
 *   - значение VTOR совпадает с адресом таблицы векторов;
 *   - счётчик прерываний SysTick растёт.
 * Второе — главное: счётчик увеличивается только если обработчик
 * реально вызывается по адресу из таблицы.
 *
 * Если VTOR не задан, SysTick ушёл бы в 0x00000000 и обработчик
 * не был бы вызван ни разу. В QEMU это даст тот же нулевой счётчик,
 * что и неверная частота, — поэтому на стенде вывод читается
 * вместе с числом: ноль означает, что прерывания не работают.
 *
 * Общее время пробы — около 1.6 с.
 */

#include "board.h"
#include "clab_trace.h"
#include "stdlib.h"

extern const uint32_t g_vector_table;

void probe_body(void)
{
    uint32_t before;
    uint32_t after;
    uint32_t saved_reload;

    print("--- vector table ---");
    print("vtor=");
    print_u32(SCB_VTOR);
    print("expected=");
    print_u32((uint32_t)(uintptr_t)&g_vector_table);

    if (SCB_VTOR == (uint32_t)(uintptr_t)&g_vector_table) {
        print("VTOR ok");
    } else {
        print("VTOR MISMATCH");
    }

    /*
     * Прерывания включаем явно: в startup.c стоит CPSID i, иначе
     * обработчик мог бы вызваться в неподходящий момент — между
     * инициализацией .bss и установкой VTOR.
     */
    board_irq_enable();

    print("--- systick irq ---");

    /*
     * Период SysTick уменьшаем до миллисекунды. Со свободным
     * периодом (2^24 тактов, около секунды) прерывание за окно
     * измерения просто не успело бы прийти, и проверка сообщила
     * бы «VTOR не работает» — а на самом деле всё исправно.
     * Короткий период отделяет «VTOR не задан» от «окно мало».
     */
    saved_reload = board_systick_period(BOARD_SYSTICK_1MS_RELOAD, 1);

    before = g_systick_ticks;
    delay_ms(100u);
    after = g_systick_ticks;
    print("ticks=");
    print_u32(after - before);

    if (after > before) {
        print("systick ok");
    } else {
        print("systick NOT RUNNING");
    }

    /* Возвращаем исходный период: счётчик один на систему. */
    (void)board_systick_period(saved_reload, 1);

    print("--- leds ---");

    /* Все три светодиода. Значение события читается из IDR, а не из
     * аргумента, — так же, как эталон читает HAL_GPIO_ReadPin. */
    led(1u, 1u);
    led(2u, 1u);
    led(3u, 1u);
    delay_ms(300u);

    led(1u, 0u);
    led(2u, 0u);
    led(3u, 0u);
    delay_ms(300u);

    print("t03 end");
}