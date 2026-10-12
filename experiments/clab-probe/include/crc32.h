#ifndef CRC32_H
#define CRC32_H

#include <stdint.h>

/*
 * CRC-32 в соглашении эталонного проекта SDK_cLAB.
 * ВНИМАНИЕ: это НЕ zlib.crc32 — XOR 0xFFFFFFFF делается после
 * каждого байта. Для "123456789" стандартный CRC-32 даёт
 * 0xCBF43926, а этот алгоритм — 0xF84117B8.
 * Подробности и обоснование — в комментарии src/crc32.c.
 */
uint32_t crc32(const uint8_t *buf, uint32_t len, uint32_t crc);

/* Контрольное значение 0xF84117B8 для строки "123456789". */
uint32_t crc32_selftest(void);

#endif /* CRC32_H */