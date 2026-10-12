/*
 * print.c — вывод в трассу.
 *
 * Обёртка над SDK_TRACE_Print. Существует отдельно, чтобы в пробах
 * писать print(...) — так же, как будет выглядеть код на языке, —
 * а не SDK_TRACE_Print, имя которого в язык не попадёт.
 */

#include "clab_trace.h"
#include "stdlib.h"

void print(const char *s)
{
    SDK_TRACE_Timestamp(TRACE_PRINT, 1u);
    SDK_TRACE_Print(s);
    SDK_TRACE_Timestamp(TRACE_PRINT, 0u);
}

void print_u32(uint32_t value)
{
    SDK_TRACE_Timestamp(TRACE_PRINT, 1u);
    SDK_TRACE_PrintU32(value);
    SDK_TRACE_Timestamp(TRACE_PRINT, 0u);
}