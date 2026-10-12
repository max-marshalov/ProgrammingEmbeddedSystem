/*
 * qemu.ld — профиль локального прогона в QEMU, машина netduinoplus2
 * (STM32F405). Отличается от clab.ld ТОЛЬКО размещением памяти.
 *
 *   clab.ld  RAM 0x2000D000 / 76K   — там живёт загрузчик cLab
 *   qemu.ld  RAM 0x20000000 / 128K  — QEMU отдаёт всю SRAM
 *
 * Адреса буферов трассы в CCM не меняются: и cLab, и QEMU имеют
 * CCM с 0x10000000, поэтому весь код общий (H12).
 */

ENTRY(Reset_Handler)

MEMORY
{
    CCMRAM (xrw) : ORIGIN = 0x10000000, LENGTH = 64K
    RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 128K
    FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 1024K
}

_min_heap_size = 0x200;
_min_stack_size = 0x400;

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
        *(.glue_7)  *(.glue_7t)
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