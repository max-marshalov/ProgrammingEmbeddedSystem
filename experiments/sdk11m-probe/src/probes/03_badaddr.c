/*
 * 03_badaddr.c — какие адреса на F427 реально дают BusFault.
 *
 * 0x80000000 и 0xFFFFFFF0 на этом экземпляре читаются как 0 и
 * исключения не дают, поэтому «недопустимый адрес» нельзя
 * определять только по отсутствию в карте памяти. Проба перебирает
 * подозрительные области и печатает адрес до чтения; если после
 * TRY нет RESULT, значит именно этот адрес и дал fault.
 */

#include "stdlib.h"
#include "trace.h"

void probe_main(void)
{
    static const uint32_t addrs[] = {
        0xE0100000u, /* reserved PPB */
        0x60000000u, /* FMC bank, без устройства */
        0x08200000u, /* за концом 2 МБ flash */
        0x1FF00000u, /* перед system memory */
        0x40000000u, /* TIM2 — валидный периферийный регион */
        0xFFFFFFFFu, /* верх карты */
    };

    print("PROBE badaddr\n");

    for (uint32_t i = 0u; i < sizeof(addrs) / sizeof(addrs[0]); i++) {
        uint32_t addr = addrs[i];
        print("TRY ");
        print_hex(addr);
        print("\n");

        volatile uint32_t *p = (volatile uint32_t *)addr;
        volatile uint32_t v = *p;

        print("RESULT ");
        print_hex(addr);
        print(" v=");
        print_hex(v);
        print("\n");
    }

    print("NO_FAULT\n");
    trace_event(TRACE_ERROR, 0u, 0x42414441u); /* "BADA" */
}
