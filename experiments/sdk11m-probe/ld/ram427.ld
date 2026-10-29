/*
 * ram427.ld — образ целиком в SRAM, загружается через OpenOCD.
 *
 * Нужен для быстрой итерации A/B по тактированию: не тратит flash
 * и отделяет ошибки загрузки от ошибок тактирования. Таблица
 * векторов идёт первой, VTOR выставляется стартапом.
 *
 * Адреса те же, что у flash427: SRAM 0x20000000..0x2002FFFF,
 * стек 0x20030000, CCM под трассу.
 */

ENTRY(Reset_Handler)

MEMORY
{
    CCMRAM (xrw) : ORIGIN = 0x10000000, LENGTH = 64K
    RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 192K
    FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 2048K
}

_min_heap_size = 0x200;
_min_stack_size = 0x800;

_estack = ORIGIN(RAM) + LENGTH(RAM);

SECTIONS
{
    .isr_vector :
    {
        . = ALIGN(4);
        __image_start = .;
        __vector_table = .;
        KEEP(*(.isr_vector))
        . = ALIGN(4);
    } > RAM

    .text :
    {
        . = ALIGN(4);
        *(.text .text.*)
        *(.glue_7) *(.glue_7t)
        KEEP(*(.init))
        KEEP(*(.fini))
        . = ALIGN(4);
    } > RAM

    .rodata :
    {
        . = ALIGN(4);
        *(.rodata .rodata.*)
        . = ALIGN(4);
    } > RAM

    _sidata = LOADADDR(.data);

    .data :
    {
        . = ALIGN(4);
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM

    __image_end = .;

    .bss :
    {
        . = ALIGN(4);
        _sbss = .;
        __bss_start__ = _sbss;
        *(.bss .bss.*)
        *(COMMON)
        . = ALIGN(4);
        _ebss = .;
        __bss_end__ = _ebss;
    } > RAM

    ._user_heap_stack (NOLOAD) :
    {
        . = ALIGN(8);
        PROVIDE(end = .);
        PROVIDE(_end = .);
        . = . + _min_heap_size;
        . = . + _min_stack_size;
        . = ALIGN(8);
    } > RAM

    /DISCARD/ :
    {
        *(.ARM.exidx*)
        *(.ARM.extab*)
    }

    .ARM.attributes 0 : { *(.ARM.attributes) }
}
