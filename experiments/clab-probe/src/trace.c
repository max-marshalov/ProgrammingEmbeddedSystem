/*
 * trace.c — запись трассы в буферы CCM.
 *
 * Дословный порт Core/Src/trace.c из эталонного проекта SDK_cLAB
 * с единственной правкой: убран printf/va_list. В языке нет
 * вариативных параметров и конкатенации str (см. docs/stdlib_spec.md),
 * поэтому форматной строки не существует — печатается ровно одна
 * строка за вызов, а числа выводятся отдельным помощником.
 *
 * Отдельно обращает внимание: сервис cLab читает буферы САМ,
 * после того как программа остановилась. Отсюда требование
 * завершать трассу через SDK_TRACE_Stop — он считает контрольную
 * сумму и сбрасывает процессор. Гипотеза H8 проверяет, что будет,
 * если этого не сделать.
 */

#include "board.h"
#include "clab_trace.h"
#include "crc32.h"

/* Указатели в CCM. Адреса абсолютные — так же, как в эталоне.
 * Наличие этих адресов в памяти проверяет §10.3 спецификации. */
static traceinfo_t *const TI = (traceinfo_t *)TRACEINFO_ADDR;
static tracelog_t *const TL = (tracelog_t *)TRACELOG_ADDR;
static uint32_t *const CRC32_SLOT = (uint32_t *)TRACECRC_ADDR;
static uint32_t g_print_addr = PRINTDATA_ADDR;

traceinfo_t *trace_info(void) { return TI; }
tracelog_t *trace_log_entry(uint32_t index) { return &TL[index]; }
uint32_t trace_log_count(void) { return TI->tracelog_size / 8u; }
uint32_t trace_print_bytes(void) { return TI->printlog_size; }

/* Число микросекунд, записанное последней меткой времени. */
static uint32_t now_us(void);

/*
 * Инициализация. Эталон обнуляет три размера, но НЕ трогает task_id —
 * поле остаётся таким, каким его оставил загрузчик. Это и есть
 * проверка гипотезы H5: можно ли не писать task_id вовсе.
 */
void MX_TRACE_Init(void)
{
    TI->printlog_size = 0u;
    TI->tracelog_size = 0u;
    TI->dumpbuf_size = 0u;
}

void SDK_TRACE_Start(void)
{
    board_dwt_enable();
    board_dwt_reset();
}

void SDK_TRACE_Stop(void)
{
    board_irq_disable();

    /*
     * Контрольная сумма считается по sizeof(traceinfo_t) + tracelog_size
     * байт начиная с TRACEINFO_ADDR. Внимание: покрываются заголовок
     * и массив записей трассировки, но НЕ буферы print и dump —
     * ровно так же, как в эталоне.
     */
    *CRC32_SLOT = crc32((const uint8_t *)TRACEINFO_ADDR,
                        (uint32_t)sizeof(traceinfo_t) + TI->tracelog_size, 0u);

    board_dwt_disable();

#ifdef PARK
    /*
     * Точка остановки только для сборки с -DPARK (профиль qemu).
     * Она нужна потому, что QEMU не моделирует VECTRESET осмысленно:
     * процессор сбрасывается, буферы обнуляются, и прочитать трассу
     * после сброса уже невозможно. В сборке для cLab этого кода нет.
     */
    probe_park();
#endif

    /* VECTRESET. Маска 0x05FA обязательна: без неё запись игнорируется.
     * Сброс нужен, чтобы сервис понял, что программа завершилась;
     * он же возвращает управление загрузчику во флеше. */
    board_system_reset();
}

/*
 * Запись одного события.
 *
 * Кодирование воспроизводит эталон в точности:
 *     eCode = (1 << 16) | (value << 8) | id
 * value ограничен байтом — иначе он занял бы маркер версии формата.
 */
void SDK_TRACE_Timestamp(uint8_t id, uint8_t value)
{
    uint32_t index = TI->tracelog_size / 8u;

    TL[index].timecode = now_us();
    TL[index].eventcode = TRACE_EVENTCODE(id, value);
    TI->tracelog_size += 8u;
}

/*
 * Кадр print: [u32 микросекунды][u8 длина][байты].
 * Длина однобайтовая, как в эталоне, поэтому строка длиннее
 * 255 байт усекается. Проверяется в probes/07 (H10).
 */
void SDK_TRACE_Print(const char *s)
{
    uint32_t len = 0u;

    while (s[len] != '\0' && len < 255u) {
        len++;
    }

    *(volatile uint32_t *)(g_print_addr + TI->printlog_size) = now_us();
    TI->printlog_size += 4u;

    *(volatile uint8_t *)(g_print_addr + TI->printlog_size) = (uint8_t)len;
    TI->printlog_size += 1u;

    for (uint32_t i = 0; i < len; i++) {
        *(volatile uint8_t *)(g_print_addr + TI->printlog_size) = (uint8_t)s[i];
        TI->printlog_size += 1u;
    }
}

/*
 * Вспомогательная печать числа. Не часть контракта: в языке нет
 * вариативных параметров, поэтому printf-формат недоступен.
 *
 * Границы указаны с запасом: у uint32 не больше десяти цифр, а
 * нулевой терминатор ставится строго перед первой заполненной
 * позицией. Раньше здесь стоял buf[11] = '\0', и при десятизначном
 * числе это затирало младшую цифру — ошибка поймана сверкой вывода
 * с tools/clab_decode.py.
 */
/*
 * Десятичный вывод без printf: одна функция sprintf на стеке —
 * заметная цена для образа, а формат нужен ровно один.
 *
 * Нуль завершает строку ПОСЛЕ последней цифры. Раньше он ставился на
 * позицию перед первой цифрой, и переданный указатель оказывался
 * незавершённым: strlen уходил дальше, в неинициализированный стек,
 * и в терминал cLab попадал мусор после каждого числа. Заметно было
 * на стенде: рядом с любым print_u32 печатались байты вида "H...".
 */
void SDK_TRACE_PrintU32(uint32_t value)
{
    char buf[12];
    int n = 0;
    int i, j;

    if (value == 0u) {
        SDK_TRACE_Print("0");
        return;
    }

    /* 11 цифр максимум (uint32 = 10 цифр), плюс один байт под '\0'. */
    while (value > 0u && n < 11) {
        buf[n++] = (char)('0' + (uint32_t)(value % 10u));
        value /= 10u;
    }
    buf[n] = '\0';

    /* Цифры набирались с конца — разворачиваем на месте. */
    for (i = 0, j = n - 1; i < j; i++, j--) {
        char t = buf[i];
        buf[i] = buf[j];
        buf[j] = t;
    }

    SDK_TRACE_Print(buf);
}

/* --- внутреннее ---------------------------------------------------- */

static uint32_t now_us(void)
{
    return board_cycles() / BOARD_CYCCNT_PER_US;
}