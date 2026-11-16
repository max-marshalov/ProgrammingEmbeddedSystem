/* Минимальный рантайм скалярного подмножества Луча для Cortex-M4. */
#include <stdint.h>

#if !defined(__arm__) || !defined(__thumb__) || !defined(__ARM_ARCH_7EM__)
#error "This runtime requires an ARMv7E-M Thumb target"
#endif
_Static_assert(sizeof(void *) == 4, "This runtime requires 32-bit pointers");
_Static_assert(sizeof(uint32_t) == 4, "This runtime requires 32-bit uint32_t");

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
