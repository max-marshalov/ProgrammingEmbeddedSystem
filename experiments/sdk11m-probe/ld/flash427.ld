/*
 * flash427.ld — автономный профиль SDK-1.1M с STM32F427VIT6.
 *
 * F427: 2 МБ dual-bank flash, SRAM1+SRAM2+SRAM3 = 192 КБ,
 * CCM 64 КБ. В отличие от F407 здесь есть SRAM3 64 КБ
 * (0x20020000..0x2002FFFF), поэтому вершина стека 0x20030000.
 *
 * CCM не используется под код/данные: там лежит буфер трассы,
 * адрес которого задан абсолютно в trace.h.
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
    } > FLASH

    .text :
    {
        . = ALIGN(4);
        *(.text .text.*)
        *(.glue_7) *(.glue_7t)
        KEEP(*(.init))
        KEEP(*(.fini))
        . = ALIGN(4);
    } > FLASH

    .rodata :
    {
        . = ALIGN(4);
        *(.rodata .rodata.*)
        . = ALIGN(4);
    } > FLASH

    _sidata = LOADADDR(.data);

    .data :
    {
        . = ALIGN(4);
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM AT > FLASH

    __image_end = LOADADDR(.data) + SIZEOF(.data);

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
