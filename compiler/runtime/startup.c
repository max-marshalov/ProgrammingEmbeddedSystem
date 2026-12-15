/* Минимальный рантайм скалярного подмножества Луча для Cortex-M4. */
#include <stddef.h>
#include <stdint.h>

#if !defined(__arm__) || !defined(__thumb__) || !defined(__ARM_ARCH_7EM__)
#error "This runtime requires an ARMv7E-M Thumb target"
#endif
_Static_assert(sizeof(void *) == 4, "This runtime requires 32-bit pointers");
_Static_assert(sizeof(uint32_t) == 4, "This runtime requires 32-bit uint32_t");

/* LLVM lowers aggregate stores to AEABI memory helpers at -Os.  Keep the
 * implementations local: bare-metal links do not pull compiler-rt, and an
 * optimized byte loop here would recurse into the helper it implements. */
__attribute__((optnone)) static void *memory_fill(void *dest, size_t count, unsigned char value)
{
    unsigned char *bytes = (unsigned char *)dest;
    for (size_t i = 0; i < count; ++i) {
        bytes[i] = value;
    }
    return dest;
}

__attribute__((optnone)) static void *memory_clear(void *dest, size_t count)
{
    return memory_fill(dest, count, 0);
}

void *__aeabi_memset(void *dest, size_t count, int value)
{
    return memory_fill(dest, count, (unsigned char)value);
}

void *__aeabi_memclr(void *dest, size_t count)
{
    return memory_clear(dest, count);
}

void *__aeabi_memset4(void *dest, size_t count, int value)
{
    return memory_fill(dest, count, (unsigned char)value);
}

void *__aeabi_memclr4(void *dest, size_t count)
{
    return memory_clear(dest, count);
}

void *__aeabi_memset8(void *dest, size_t count, int value)
{
    return memory_fill(dest, count, (unsigned char)value);
}

void *__aeabi_memclr8(void *dest, size_t count)
{
    return memory_clear(dest, count);
}

/* Aggregate copies lower to the copy helpers at -Os.  memmove semantics also
 * cover the memcpy entry points: copying backwards is required only when the
 * ranges overlap, and the extra branch is irrelevant outside the frame loop. */
__attribute__((optnone)) static void *memory_move(void *dest, const void *src, size_t count)
{
    unsigned char *out = (unsigned char *)dest;
    const unsigned char *in = (const unsigned char *)src;
    if (out == in || count == 0) {
        return dest;
    }
    if ((uintptr_t)out < (uintptr_t)in) {
        for (size_t i = 0; i < count; ++i) {
            out[i] = in[i];
        }
    } else {
        for (size_t i = count; i > 0; --i) {
            out[i - 1] = in[i - 1];
        }
    }
    return dest;
}

void *__aeabi_memcpy(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

void *__aeabi_memcpy4(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

void *__aeabi_memcpy8(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

void *__aeabi_memmove(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

void *__aeabi_memmove4(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

void *__aeabi_memmove8(void *dest, const void *src, size_t count)
{
    return memory_move(dest, src, count);
}

extern uint32_t __vector_table;
extern uint32_t _sidata, _sdata, _edata, _sbss, _ebss;
extern void luch_main(void);

/* Эти символы позволяют отличить нормальное завершение от ошибки в отладчике. */
volatile uint32_t luch_program_state;
volatile uint32_t luch_error_code;
volatile uint32_t luch_fault_status;

__attribute__((noreturn)) static void park(void)
{
    for (;;) {
        __asm__ volatile ("wfi");
    }
}

__attribute__((noreturn)) void Reset_Handler(void)
{
#ifdef RTOS_LIVE
    extern void rtos_live_early(void);
    rtos_live_early();
#endif
#ifdef LUCH_DEBUG_CFI
    /* Cortex-M enters through the reset vector, with no caller's return address. */
    __asm__ volatile (".cfi_undefined lr");
#endif
    uint32_t *src = &_sidata;
    for (uint32_t *dst = &_sdata; dst < &_edata; ++dst) {
        *dst = *src++;
    }
    for (uint32_t *dst = &_sbss; dst < &_ebss; ++dst) {
        *dst = 0;
    }

    /* Таблица в ОЗУ требует переноса VTOR; барьеры обновляют конвейер. */
    *(volatile uint32_t *)0xE000ED08u = (uint32_t)&__vector_table;
    __asm__ volatile ("dsb\n\tisb" ::: "memory");

    /* Оба профиля используют hard-float ABI, поэтому разрешаем CP10/CP11. */
    *(volatile uint32_t *)0xE000ED88u |= 0xFu << 20;
    __asm__ volatile ("dsb\n\tisb" ::: "memory");

    luch_program_state = 1;
    luch_main();
    luch_program_state = 2;
    park();
}

/* Код ошибки сохраняется в памяти и в R0 непосредственно на BKPT. */
__attribute__((noreturn)) void __luch_runtime_error(uint32_t code)
{
    luch_error_code = code;
    luch_program_state = 3;
    __asm__ volatile ("mov r0, %0\n\tbkpt #0" :: "r" (code) : "r0", "memory");
    park();
}

/* Аппаратное исключение не вызывает BKPT и не устанавливает код языка. */
__attribute__((noreturn)) void __luch_default_handler(void)
{
    luch_fault_status = *(volatile uint32_t *)0xE000ED2Cu; /* HFSR */
    luch_program_state = 4;
    park();
}
