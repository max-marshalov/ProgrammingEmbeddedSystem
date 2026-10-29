/*
 * crc32.c — CRC-32 в соглашении SDK_cLAB.
 *
 * Это НЕ zlib.crc32: XOR 0xFFFFFFFF выполняется после каждого байта,
 * а не один раз в начале и один раз в конце. Для "123456789"
 * получается 0x10727FA2 (zlib — 0xCBF43926).
 *
 * Алгоритм скопирован из experiments/clab-probe/src/crc32.c, где он
 * сверен с эталоном SDK_cLAB. Здесь он нужен, чтобы класть в CCM
 * контрольную сумму, которую host-декодер проверяет после прогона.
 */

#include "crc32.h"

#define CRC32_POLY 0xEDB88320u

static uint32_t s_crc_table[256];
static int s_table_ready;

static void build_table(void)
{
    for (uint32_t i = 0; i < 256u; i++) {
        uint32_t c = i;
        for (int k = 0; k < 8; k++) {
            c = (c & 1u) ? (CRC32_POLY ^ (c >> 1)) : (c >> 1);
        }
        s_crc_table[i] = c;
    }
    s_table_ready = 1;
}

uint32_t crc32(const uint8_t *buf, uint32_t len, uint32_t crc)
{
    if (!s_table_ready) {
        build_table();
    }
    for (uint32_t i = 0; i < len; i++) {
        crc = ((crc >> 8) & 0x00FFFFFFu) ^ s_crc_table[(crc ^ buf[i]) & 0xFFu];
        crc ^= 0xFFFFFFFFu;
    }
    return crc;
}
