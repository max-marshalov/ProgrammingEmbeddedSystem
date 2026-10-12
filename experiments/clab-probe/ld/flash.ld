/*
 * flash.ld — профиль автономного стенда SDK-1.1M.
 *
 * Образ лежит во флеше и выполняется оттуда. Отличается от двух
 * предыдущих не только памятью, но и тем, что .data и .bss больше
 * не соседствуют с кодом: появляется AT > FLASH, и стартап реально
 * копирует .data из флеша в ОЗУ.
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
    } > FLASH

    .text :
    {
        . = ALIGN(4);
        *(.text .text.*)
        *(.glue_7)  *(.glue_7t)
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

    /* Выполняется в ОЗУ, загружается из флеша — единственное место
       во всём проекте, где эти адреса расходятся. */
    .data :
    {
        . = ALIGN(4);
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM AT > FLASH

    /*
     * Границы образа для профиля flash считаются по файлу во флеше,
     * поэтому конец образа — это загрузочный адрес .data, а не
     * __image_end: данные лежат в ОЗУ, а в образ попадают из флеша.
     */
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