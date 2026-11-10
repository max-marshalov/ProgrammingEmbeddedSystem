/* SDK-1.1M STM32F427: образ из встроенной flash, стек в SRAM1-3. */
ENTRY(Reset_Handler)
MEMORY {
    FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 2048K
    RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 192K
}
_estack = ORIGIN(RAM) + LENGTH(RAM);
SECTIONS {
    .isr_vector : ALIGN(512) {
        __image_start = .;
        __vector_table = .;
        KEEP(*(.isr_vector))
    } > FLASH
    .text : ALIGN(4) { *(.text .text.*) *(.glue_7 .glue_7t) } > FLASH
    .rodata : ALIGN(4) { *(.rodata .rodata.*) } > FLASH
    .data : ALIGN(4) {
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM AT > FLASH
    _sidata = LOADADDR(.data);
    __image_end = LOADADDR(.data) + SIZEOF(.data);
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
