/* netduinoplus2 (STM32F405): образ и данные расположены в SRAM. */
ENTRY(Reset_Handler)
MEMORY {
    RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 128K
}
_estack = ORIGIN(RAM) + LENGTH(RAM);
SECTIONS {
    .isr_vector : ALIGN(512) {
        __image_start = .;
        __vector_table = .;
        KEEP(*(.isr_vector))
    } > RAM
    .text : ALIGN(4) { *(.text .text.*) *(.glue_7 .glue_7t) } > RAM
    .rodata : ALIGN(4) { *(.rodata .rodata.*) } > RAM
    .data : ALIGN(4) {
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM
    _sidata = LOADADDR(.data);
    __image_end = .;
    .bss (NOLOAD) : ALIGN(4) {
        _sbss = .;
        *(.bss .bss.*) *(COMMON)
        . = ALIGN(4);
        _ebss = .;
    } > RAM
    ASSERT(_ebss <= _estack - 0x800, "RAM overflow: less than 2 KiB remains for stack")
    /DISCARD/ : { *(.ARM.exidx*) *(.ARM.extab*) }
    .ARM.attributes 0 : { *(.ARM.attributes) }
}
