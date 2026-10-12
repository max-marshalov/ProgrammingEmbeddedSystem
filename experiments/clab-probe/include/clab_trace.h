/*
 * clab_trace.h — контракт трассировки ITMO.cLab.
 *
 * Выдержан из эталонного проекта docs/vendor/SDK_cLAB/Core/{Inc/trace.h,Src/trace.c}
 * с единственной правкой: убрана зависимость от HAL и libc (printf/strlen).
 * Адреса и кодирование событий должны совпадать с эталоном побайтово —
 * это и есть предмет проверки гипотезы H3.
 *
 * Почему адреса абсолютные, а не через линкер: буферы трассы лежат в CCM
 * (core-coupled memory) и НЕ являются обычной памятью программы. Загрузчик
 * cLab читает их напрямую по этим адресам после останова образа.
 * Адреса одинаковы для профилей clab и qemu, потому что CCM начинается
 * с 0x10000000 и там, и там — см. ld/clab.ld и ld/qemu.ld.
 */

#ifndef CLAB_TRACE_H
#define CLAB_TRACE_H

#include <stdint.h>

/* ------------------------------------------------------------------ */
/* Адреса буферов в CCM                                              */
/* ------------------------------------------------------------------ */

#define TRACECRC_ADDR   0x10000000u /* CRC32 всего блока трассы, u32      */
#define TRACEINFO_ADDR  0x10000004u /* заголовок, см. traceinfo_t         */
#define TRACELOG_ADDR   0x10000014u /* массив записей, см. tracelog_t      */
#define PRINTDATA_ADDR  0x10005000u /* поток кадров print                  */
#define DUMPBUF_ADDR    0x1000A000u /* поток кадров dump                  */

/* Границы буферов: запись за пределами молча портит следующий буфер,
 * поэтому их проверяет tools/clab_decode.py. */
#define TRACELOG_END    PRINTDATA_ADDR              /* 0x10005014 -> 2557 записей */
#define PRINTDATA_END   DUMPBUF_ADDR                /* 0x1000A000 -> 20480 байт  */
#define DUMPBUF_END     0x10010000u                 /* конец CCM                 */

/* ------------------------------------------------------------------ */
/* Коды событий                                                      */
/* ------------------------------------------------------------------ */

#define TRACE_LED1 0x01u /* зелёный  */
#define TRACE_LED2 0x02u /* жёлтый   */
#define TRACE_LED3 0x03u /* красный  */
#define TRACE_PRINT 0x04u
#define TRACE_DUMP 0x05u

#define TRACE_P0 0x10u /* пользовательские события P0..P9 */
#define TRACE_P1 0x11u
#define TRACE_P2 0x12u
#define TRACE_P3 0x13u
#define TRACE_P4 0x14u
#define TRACE_P5 0x15u
#define TRACE_P6 0x16u
#define TRACE_P7 0x17u
#define TRACE_P8 0x18u
#define TRACE_P9 0x19u

/* ------------------------------------------------------------------ */
/* Кодирование                                                       */
/* ------------------------------------------------------------------ */

/*
 * eventcode собирается в эталоне так:
 *     eCode = (eCode << 8) + 0x01;
 *     eCode = (eCode << 8) + value;
 *     eCode = (eCode << 8) + id;
 * то есть eventcode = (1 << 16) | (value << 8) | id.
 * В little-endian это байты [id, value, 0x01, 0x00].
 * Третий байт (0x01) — маркер версии формата, он всегда равен 1.
 */
#define TRACE_EVENTCODE(id, value) \
    ((uint32_t)0x00010000u | ((uint32_t)(value) << 8) | (uint32_t)(id))

/* ------------------------------------------------------------------ */
/* Структуры, повторяющие раскладку эталона                         */
/* ------------------------------------------------------------------ */

typedef struct {
    uint32_t tracelog_size;  /* в БАЙТАХ, +8 на запись, НЕ в записях */
    uint32_t printlog_size;  /* в байтах                             */
    uint32_t dumpbuf_size;   /* в байтах                             */
    uint32_t task_id;        /* эталон его не пишет, остаётся 0 (H5) */
} traceinfo_t;

typedef struct {
    uint32_t timecode;   /* микросекунды от старта трассы */
    uint32_t eventcode;  /* см. TRACE_EVENTCODE           */
} tracelog_t;

/* ------------------------------------------------------------------ */
/* API, повторяющее имена эталона                                    */
/* ------------------------------------------------------------------ */

void MX_TRACE_Init(void);
void SDK_TRACE_Start(void);
void SDK_TRACE_Stop(void);
void SDK_TRACE_Timestamp(uint8_t id, uint8_t value);
void SDK_TRACE_Print(const char *s);

/* ------------------------------------------------------------------ */
/* Помощники для проб (не часть контракта, в эталоне их нет)         */
/* ------------------------------------------------------------------ */

/* Печать беззнакового числа в десятичной записи. В языке нет
 * вариативных параметров и конкатенации str, поэтому printf-формат
 * недоступен — печатаем в несколько вызовов. */
void SDK_TRACE_PrintU32(uint32_t value);

/* Сырой доступ к буферам — нужен пробам наполнения (H10). */
traceinfo_t *trace_info(void);
tracelog_t *trace_log_entry(uint32_t index);
uint32_t trace_log_count(void);
uint32_t trace_print_bytes(void);

#endif /* CLAB_TRACE_H */