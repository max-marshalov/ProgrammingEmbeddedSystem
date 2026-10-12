/*
 * board.c — работа с системными регистрами Cortex-M4 и портом D.
 *
 * Здесь нет обращений к RCC за текущей частотой тактов. Это сделано
 * намеренно: эталонный проект читает HAL_RCC_GetHCLKFreq() исключительно
 * ради делителя в метке времени трассы, а сам RCC он настраивает
 * полным деревом (HSE 25 МГц -> PLL -> 168 МГц).
 *
 * Тактирование не настраивается намеренно: BOARD_HCLK_HZ в board.h
 * равен 25000000, и это измеренная величина, а не предположение.
 * Загрузчик оставляет доску на HSE (RCC_CFGR.SWS = 2), частота
 * кварца 25 МГц подтверждена пробой 13 по лимиту времени сервиса,
 * а AHB после сброса не делится, так что HCLK равен HSE.
 */

#include "board.h"

/* Определяются скриптом линковки; см. ld/clab.ld. */
extern const uint32_t __image_start;
extern const uint32_t __image_end;

/* Ссылка на __image_start нужна компоновщику: без неё символ
 * может выпасть из образа при --gc-sections. */
const uint32_t *const image_start_ref = &__image_start;

volatile uint32_t g_systick_ticks;

/*
 * Период SysTick в свободном режиме: 2^24 / BOARD_HCLK_HZ секунд,
 * при 25 МГц это 671 мс. Необходимо для проверки H2 —
 * счётчик g_systick_ticks растёт только если обработчик реально
 * вызывается по адресу из таблицы векторов.
 *
 * TICKINT здесь обязателен: без него счётчик крутится, но
 * прерывание не генерируется и SysTick_Handler не вызывается
 * ни разу. На это вполне можно нарваться, думая, что SysTick
 * «работает», потому что COUNTFLAG выставляется — а прерывания
 * при этом нет. Проба 03 выводит «systick NOT RUNNING», если
 * счётчик не растёт.
 */
#define SYST_RVR_FREE 0x00FFFFFFu

void board_init(void)
{
    SYST_CSR = 0u;
    SYST_RVR = SYST_RVR_FREE;
    SYST_CVR = 0u;
    SYST_CSR = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE | SYST_CSR_TICKINT;

    board_dwt_enable();
    board_dwt_reset();
}

/*
 * Перенастроить SysTick на свой период.
 *
 * Зачем это нужно. Свободный период — 2^24 тактов, то есть примерно
 * 0.67 с при 25 МГц. Прерывание за такой срок приходит один раз,
 * и коротким измерением (100 мс) его не поймать: счётчик останется
 * нулевым, хотя VTOR настроен верно и прерывания работают.
 *
 * То есть проверка «прерывания не идут» по короткому окну даёт
 * ложный отрицательный результат. Чтобы отличить «VTOR не задан»
 * от «окно слишком короткое», период надо сделать заведомо меньше
 * окна измерения.
 *
 * reload — такты до переполнения; ticks_irq — включить ли
 * прерывание. Возвращает прежний период, чтобы вызывающий мог
 * восстановить его: счётчик один на всю систему, и его молчаливая
 * перенастройка заделает чужие измерения времени.
 */
uint32_t board_systick_period(uint32_t reload, int ticks_irq)
{
    uint32_t saved = SYST_RVR;

    SYST_CSR = 0u;
    SYST_RVR = reload;
    SYST_CVR = 0u;
    SYST_CSR = SYST_CSR_CLKSOURCE | SYST_CSR_ENABLE |
               (ticks_irq ? SYST_CSR_TICKINT : 0u);
    return saved;
}

void board_irq_disable(void)
{
    __asm__ volatile("cpsid i" ::: "memory");
}

void board_irq_enable(void)
{
    __asm__ volatile("cpsie i" ::: "memory");
}

void board_system_reset(void)
{
    __asm__ volatile("dsb" ::: "memory");
    SCB_AIRCR = SCB_AIRCR_VECTRESET;
    __asm__ volatile("dsb" ::: "memory");
    /* На F407 сброс не мгновенный: запись в AIRCR вступает в силу
     * только после выполнения не менее двух циклов шины. Следующая
     * инструкция нужна как задержка. */
    for (volatile int i = 0; i < 8; i++) {
    }
}

uint32_t board_cycles(void)
{
    return DWT_CYCCNT;
}

uint32_t board_micros(void)
{
    return DWT_CYCCNT / BOARD_CYCCNT_PER_US;
}

void board_dwt_enable(void)
{
    /* DEMCR.TRCENA включает трассировочный счётчик целиком,
     * DWT_CTRL.CYCCNTENA — сам счётчик. */
    DWT_DEMCR |= DWT_DEMCR_TRCENA;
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

#ifdef PARK
/*
 * Точка остановки для QEMU. Объявлена без inline и никогда не
 * возвращается — адрес функции используется как цель breakpoint
 * в tools/run_qemu.sh.
 */
__attribute__((noinline, used)) void probe_park(void)
{
    for (;;) {
        __asm__ volatile("nop");
    }
}
#endif