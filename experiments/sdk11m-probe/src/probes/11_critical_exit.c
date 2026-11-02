/*
 * 11_critical_exit.c — модельные выходы из @critical.
 *
 * Проверяются нормальный выход, return, break и continue внутри
 * области, а также break из вложенной области, покидающий внешний
 * цикл. Это C-модель; компилятор luch должен порождать ровно такие
 * restore-последовательности, но сама проба не доказывает codegen.
 */

#include "board.h"
#include "critical.h"
#include "stdlib.h"
#include "trace.h"

static volatile uint32_t g_sink;

static uint32_t path_normal(void)
{
    uint32_t saved = critical_enter();
    g_sink++;
    critical_exit(saved);
    return critical_state();
}

static uint32_t path_return(void)
{
    uint32_t saved = critical_enter();
    g_sink++;
    if (g_sink != 0u) {
        critical_exit(saved);
        return critical_state();
    }
    critical_exit(saved);
    return critical_state();
}

static uint32_t path_break_inside(void)
{
    uint32_t saved = critical_enter();
    for (uint32_t i = 0u; i < 3u; i++) {
        if (i == 1u) {
            break; /* выход из цикла, область @critical остаётся */
        }
        g_sink++;
    }
    critical_exit(saved);
    return critical_state();
}

static uint32_t path_continue_inside(void)
{
    uint32_t saved = critical_enter();
    for (uint32_t i = 0u; i < 3u; i++) {
        if (i == 1u) {
            continue; /* остаёмся внутри области */
        }
        g_sink++;
    }
    critical_exit(saved);
    return critical_state();
}

static uint32_t path_break_outer(void)
{
    for (uint32_t i = 0u; i < 3u; i++) {
        uint32_t saved = critical_enter();
        g_sink++;
        critical_exit(saved);
        break; /* область уже закрыта, break покидает цикл */
    }
    return critical_state();
}

static uint32_t path_nested_break(void)
{
    uint32_t outer = critical_enter();
    for (uint32_t i = 0u; i < 3u; i++) {
        uint32_t inner = critical_enter();
        if (i == 0u) {
            /* break покидает внешний цикл: закрыть inner и outer. */
            critical_exit(inner);
            critical_exit(outer);
            return critical_state();
        }
        critical_exit(inner);
    }
    critical_exit(outer);
    return critical_state();
}

void probe_main(void)
{
    print("PROBE critical_exit\n");

    uint32_t normal = path_normal();
    uint32_t ret = path_return();
    uint32_t brk = path_break_inside();
    uint32_t cont = path_continue_inside();
    uint32_t outer = path_break_outer();
    uint32_t nested = path_nested_break();
    uint32_t final_state = critical_state();

    print("EXIT normal=");
    print_u32(normal);
    print(" return=");
    print_u32(ret);
    print(" break=");
    print_u32(brk);
    print(" continue=");
    print_u32(cont);
    print(" outer=");
    print_u32(outer);
    print(" nested=");
    print_u32(nested);
    print(" final=");
    print_u32(final_state);
    print("\n");

    trace_event(TRACE_CRITICAL,
                (normal << 24) | (ret << 16) | (brk << 8) | cont,
                (outer << 24) | (nested << 16) | (final_state << 8));
}
