#ifndef CRC32_H
#define CRC32_H

#include <stdint.h>

/*
 * CRC-32 в соглашении SDK_cLAB: XOR 0xFFFFFFFF после каждого байта.
 * Для "123456789" результат 0x10727FA2 (zlib даёт 0xCBF43926).
 */
uint32_t crc32(const uint8_t *buf, uint32_t len, uint32_t crc);

#endif
