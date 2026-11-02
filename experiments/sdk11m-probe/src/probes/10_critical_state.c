/*
 * 10_critical_state.c — PRIMASK вокруг @critical: вход, вложенность,
 * восстановление и вход в секцию при уже замаскированных прерываниях.
 *
 * Модель компилятора: critical_enter() возвращает старое значение
 * PRIMASK, critical_exit() возвращает именно его. Проверяются только
 * состояния; время маски измеряется в 13_critical_time.
 */

#include "board.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

static volatile uint32_t g_sink;

static __attribute__((noinline)) uint32_t enter_leave_inside(void)
{
    uint32_t saved = critical_enter();
    uint32_t inside = critical_state();
    g_sink += inside;
    critical_exit(saved);
    return inside;
}

void probe_main(void)
{
    print("PROBE critical_state\n");

    uint32_t before = critical_state();

    uint32_t s1 = critical_enter();
    uint32_t a1 = critical_state();

    uint32_t s2 = critical_enter();
    uint32_t a2 = critical_state();

    uint32_t s3 = critical_enter();
    uint32_t a3 = critical_state();

    critical_exit(s3);
    uint32_t b2 = critical_state();

    critical_exit(s2);
    uint32_t b1 = critical_state();

    critical_exit(s1);
    uint32_t after = critical_state();

    print("STATE before=");
    print_u32(before);
    print(" enter1=");
    print_u32(a1);
    print(" enter2=");
    print_u32(a2);
    print(" enter3=");
    print_u32(a3);
    print(" exit3=");
    print_u32(b2);
    print(" exit2=");
    print_u32(b1);
    print(" exit1=");
    print_u32(after);
    print("\n");

    /* Вход при уже установленном PRIMASK=1: сохранённое состояние 1,
     * выход должен оставить 1, а не снять маску. */
    critical_disable();
    uint32_t pre_masked = critical_state();
    uint32_t sm = critical_enter();
    uint32_t in_masked = critical_state();
    critical_exit(sm);
    uint32_t post_masked = critical_state();
    critical_enable();
    uint32_t final_state = critical_state();

    print("MASKED pre=");
    print_u32(pre_masked);
    print(" saved=");
    print_u32(sm);
    print(" inside=");
    print_u32(in_masked);
    print(" restored=");
    print_u32(post_masked);
    print(" final=");
    print_u32(final_state);
    print("\n");

    /* Граница функции: сохранение не обязано жить в одном frame. */
    uint32_t fn_inside = enter_leave_inside();
    uint32_t fn_after = critical_state();
    print("CALL inside=");
    print_u32(fn_inside);
    print(" after=");
    print_u32(fn_after);
    print("\n");

    trace_event(TRACE_CRITICAL, (before << 24) | (a1 << 16) |
                                    (a2 << 8) | a3,
                (b2 << 24) | (b1 << 16) | (after << 8) | fn_after);
}
