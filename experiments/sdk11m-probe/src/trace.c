/*
 * trace.c — послепрогонная трасса в CCM.
 *
 * Standalone-профиль не имеет сервиса cLab, поэтому трасса нужна не
 * для Event chart, а как durable-запись после остановки: OpenOCD
 * вычитывает 0x10000000.. и host-декодер проверяет CRC. Формат
 * сознательно простой: заголовок + count записей по 16 байт.
 */

#include "board.h"
#include "crc32.h"
#include "trace.h"

typedef struct {
    uint32_t magic;
    uint32_t count;
    uint32_t capacity;
    uint32_t crc;
    uint32_t state; /* 0 — не инициализирована, 1 — пишется, 2 — закрыта */
    uint32_t reserved[3];
} trace_info_t;

typedef struct {
    uint32_t cycles;
    uint32_t tag;
    uint32_t a;
    uint32_t b;
} trace_entry_t;

static trace_info_t *const TI = (trace_info_t *)HW_TRACE_BASE;
static trace_entry_t *const TE =
    (trace_entry_t *)(HW_TRACE_BASE + sizeof(trace_info_t));

void trace_init(void)
{
    TI->magic = HW_TRACE_MAGIC;
    TI->count = 0u;
    TI->capacity = HW_TRACE_CAP;
    TI->crc = 0u;
    TI->state = 1u;
    for (uint32_t i = 0; i < 3u; i++) {
        TI->reserved[i] = 0u;
    }
}

void trace_event(uint32_t tag, uint32_t a, uint32_t b)
{
    if (TI->magic != HW_TRACE_MAGIC || TI->state != 1u) {
        return;
    }
    if (TI->count >= TI->capacity) {
        return;
    }
    TE[TI->count].cycles = board_cycles();
    TE[TI->count].tag = tag;
    TE[TI->count].a = a;
    TE[TI->count].b = b;
    TI->count++;
}

void trace_finish(void)
{
    if (TI->magic != HW_TRACE_MAGIC || TI->state != 1u) {
        return;
    }
    /* state входит в CRC, поэтому сначала закрываем трассу, потом
     * считаем сумму. Иначе decoder увидит state=2, а сумма посчитана
     * при state=1 — ровно это и дало MISMATCH на первом прогоне. */
    TI->state = 2u;
    TI->crc = 0u;
    TI->crc = crc32((const uint8_t *)TI,
                    (uint32_t)sizeof(trace_info_t) +
                        TI->count * (uint32_t)sizeof(trace_entry_t),
                    0u);
}

uint32_t trace_count(void)
{
    return TI->count;
}
