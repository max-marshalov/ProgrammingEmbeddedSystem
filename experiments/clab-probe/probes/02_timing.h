/*
 * 02_timing — метки времени трассы (H6).
 *
 * Гипотеза H6: дерево тактов настраивать не нужно. После сброса
 * F407 работает от внутреннего HSI 16 МГц, DWT_CYCCNT там считает,
 * и для перевода в микросекунды достаточно делителя 16.
 * Эталон же поднимает HSE 25 МГц -> PLL -> 168 МГц, но обращается
 * к RCC только за этой константой.
 *
 * Проба собирает три независимых свидетельства:
 *
 *   1. RCC_CFGR.SWS — два бита прямо говорят, от чего питается
 *      процессор сейчас: HSI, HSI48, HSE или PLL. Это точный ответ,
 *      не зависящий от измерений.
 *   2. RCC_PLLCFGR — если источник всё-таки PLL, здесь видны PLLN и
 *      PLLP, по которым частота считается однозначно.
 *   3. SYST_CALIB — заводская калибровка SysTick: сколько тактов
 *      укладывается в 10 мс. Позволяет вывести HCLK независимо.
 *
 * Плюс события с интервалами около 200 мс — по меткам времени в
 * Event chart на реальном стенде будет видно, совпадают ли интервалы
 * с заданными. Если делитель 16 ошибочен, интервалы окажутся
 * в десять раз короче.
 *
 * Общее время пробы — около 1.2 с, что с запасом укладывается
 * в лимит примерно в 8 секунд.
 */

#include "board.h"
#include "clab_trace.h"
#include "stdlib.h"

/* RCC_CFGR: биты [3:2] SWS — фактический источник системной частоты.
 *   00 = HSI, 01 = HSI48, 10 = HSE, 11 = PLL  */
#define RCC_PLLCFGR (*(volatile uint32_t *)0x40023804u)
#define RCC_CFGR (*(volatile uint32_t *)0x40023808u)
#define SYST_CALIB (*(volatile uint32_t *)0xE000E01Cu)

static const char *clock_source_name(uint32_t sws)
{
    switch (sws) {
    case 0u: return "HSI";
    case 1u: return "HSI48";
    case 2u: return "HSE";
    default: return "PLL";
    }
}

void probe_body(void)
{
    uint32_t sws = (RCC_CFGR >> 2) & 3u;

    print("--- clocks ---");
    print("sws=");
    print_u32(sws);
    print(clock_source_name(sws));

    print("pllcfgr=");
    print_u32(RCC_PLLCFGR);

    print("syst_calib=");
    print_u32(SYST_CALIB);

    /* Сырое значение счётчика — по нему на реальном стенде видно,
     * действительно ли DWT считает (в QEMU всегда 0). */
    print("cyccnt_start=");
    print_u32(board_cycles());

    /* Четыре интервала по 200 мс. При верном делителе в Event chart
     * будут промежутки около 200000 мкс; при ошибочном — около 20000,
     * потому что реальная частота в десять раз выше предполагаемой. */
    for (uint32_t i = 0; i < 4u; i++) {
        SDK_TRACE_Timestamp(TRACE_P0, (uint8_t)i);
        delay_ms(200u);
    }

    print("cyccnt_end=");
    print_u32(board_cycles());

    print("t02 end");
}