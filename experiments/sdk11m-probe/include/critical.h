/*
 * critical.h — C-модель будущего оператора @critical.
 *
 * Это не реализация @critical в luch: здесь проверяется только
 * аппаратная последовательность, которую должен породить компилятор:
 *
 *   mrs   rX, PRIMASK
 *   cpsid i
 *   ... критическая секция ...
 *   msr   PRIMASK, rX
 *
 * critical_enter() возвращает предыдущее состояние PRIMASK. Его нужно
 * вернуть в critical_exit(), в том числе на путях return/break/continue.
 * Вложенность работает естественно: внутренний вход вернёт 1 и ничего
 * не изменит, внутренний выход восстановит 1, внешний — исходное 0.
 */

#ifndef CRITICAL_H
#define CRITICAL_H

#include <stdint.h>

static inline uint32_t critical_state(void)
{
    uint32_t state;
    __asm__ volatile("mrs %0, primask" : "=r"(state)::"memory");
    return state;
}

static inline uint32_t critical_enter(void)
{
    uint32_t state = critical_state();
    __asm__ volatile("cpsid i" ::: "memory");
    return state;
}

static inline void critical_exit(uint32_t state)
{
    __asm__ volatile("msr primask, %0" : : "r"(state) : "memory");
}

/* Только для проверки входа в секцию при уже замаскированных
 * прерываниях; в luch-коде таких функций нет. */
static inline void critical_disable(void)
{
    __asm__ volatile("cpsid i" ::: "memory");
}

static inline void critical_enable(void)
{
    __asm__ volatile("cpsie i" ::: "memory");
}

#endif
