/*
 * 00_identity.c — кто на стенде и какая у него память.
 *
 * Вопросы:
 *   - DEV_ID 0x419 (F42x/43x) и 2048 КБ flash;
 *   - SRAM1 112 КБ, SRAM2 16 КБ, SRAM3 64 КБ (есть только у F42x);
 *   - CCM 64 КБ;
 *   - что оставил после сброса RCC (ожидается HSI 16 МГц).
 *
 * Проверка памяти неразрушающая: сохраняет четыре слова, пишет
 * образец, проверяет и восстанавливает. Адреса выбраны вне образа
 * и вне стека.
 */

#include "board.h"
#include "clock.h"
#include "stdlib.h"
#include "trace.h"

static void mem_test(const char *name, uint32_t addr)
{
    volatile uint32_t *p = (volatile uint32_t *)addr;
    uint32_t s0 = p[0];
    uint32_t s1 = p[1];
    uint32_t s2 = p[2];
    uint32_t s3 = p[3];

    p[0] = 0xA5A5A5A5u;
    p[1] = 0x5A5A5A5Au;
    p[2] = addr;
    p[3] = ~addr;

    int ok = (p[0] == 0xA5A5A5A5u) && (p[1] == 0x5A5A5A5Au) &&
             (p[2] == addr) && (p[3] == ~addr);

    p[0] = s0;
    p[1] = s1;
    p[2] = s2;
    p[3] = s3;

    print("MEM ");
    print(name);
    print(" addr=");
    print_hex(addr);
    print(" ok=");
    print_u32(ok ? 1u : 0u);
    print("\n");
}

void probe_main(void)
{
    uint32_t idcode = DBGMCU_IDCODE;

    print("PROBE identity\n");
    print("IDCODE=");
    print_hex(idcode);
    print(" DEV_ID=");
    print_hex(idcode & 0xFFFu);
    print(" REV_ID=");
    print_hex((idcode >> 16u) & 0xFFFFu);
    print("\n");

    print("FLASH_SIZE_KB=");
    print_u32((uint32_t)FLASH_SIZE_REG);
    print("\n");

    print("UID=");
    print_hex(UID0);
    print_hex(UID1);
    print_hex(UID2);
    print("\n");

    print("CLOCK hz=");
    print_u32(clock_hz());
    print(" apb1=");
    print_u32(clock_apb1_hz());
    print(" apb2=");
    print_u32(clock_apb2_hz());
    print(" fallback=");
    print_u32(g_clock_fallback);
    print("\n");

    print("RCC CR=");
    print_hex(RCC_CR);
    print(" PLLCFGR=");
    print_hex(RCC_PLLCFGR);
    print(" CFGR=");
    print_hex(RCC_CFGR);
    print(" ACR=");
    print_hex(FLASH_ACR);
    print("\n");

    mem_test("SRAM1", 0x20008000u);
    mem_test("SRAM2", 0x2001C000u);
    mem_test("SRAM3", 0x20020000u);
    mem_test("SRAM3_HI", 0x2002E000u);
    mem_test("CCM", 0x1000F000u);

    trace_event(TRACE_CLOCK, clock_hz(), idcode);
    print("DONE_PROBE\n");
}
