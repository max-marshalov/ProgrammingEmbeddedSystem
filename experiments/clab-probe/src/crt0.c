/*
 * crt0.c — то, что обычно берётся из libc.
 *
 * Сборка freestanding без libc не даёт ни memcpy, ни memset.
 * Наш код их почти не использует, но новые аллокаторы и отладчик
 * могут, а отсутствие символа приведёт к невнятной ошибке линковки.
 *
 * Все три функции помечены no_builtin: иначе clang на этапе
 * codegen подставит рекурсивный вызов memset вместо memset.
 */

#include <stdint.h>
#include <stddef.h>

void *memset(void *dst, int value, size_t n);
void *memcpy(void *dst, const void *src, size_t n);

__attribute__((no_builtin)) void *memset(void *dst, int value, size_t n)
{
    uint8_t *d = (uint8_t *)dst;
    while (n--) {
        *d++ = (uint8_t)value;
    }
    return dst;
}

__attribute__((no_builtin)) void *memcpy(void *dst, const void *src, size_t n)
{
    uint8_t *d = (uint8_t *)dst;
    const uint8_t *s = (const uint8_t *)src;
    while (n--) {
        *d++ = *s++;
    }
    return dst;
}

/* Сравнение для проверки целостности трассы и строк. */
__attribute__((no_builtin)) int memcmp(const void *a, const void *b, size_t n)
{
    const uint8_t *x = (const uint8_t *)a;
    const uint8_t *y = (const uint8_t *)b;
    while (n--) {
        if (*x != *y) {
            return (int)*x - (int)*y;
        }
        x++;
        y++;
    }
    return 0;
}