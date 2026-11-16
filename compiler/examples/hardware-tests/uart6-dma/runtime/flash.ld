/* Только DMA loopback F427. Не использовать с обычным linker profile. */
ENTRY(Reset_Handler)
MEMORY {
    FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 2048K
    RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 0x1FF00
    DMA (rw) : ORIGIN = 0x2001FF00, LENGTH = 0x100
    STACK (rw) : ORIGIN = 0x20020000, LENGTH = 64K
}
_estack = ORIGIN(STACK) + LENGTH(STACK);
_stack_bottom = ORIGIN(STACK);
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
    .dma (NOLOAD) : ALIGN(4) {
        __dma_rx = .;
        . += 16;
        __dma_tx = .;
        . += 16;
        __dma_end = .;
    } > DMA
    ASSERT(_ebss <= ORIGIN(DMA), "RAM overlaps DMA reservation")
    ASSERT(__dma_rx == 0x2001FF00 && __dma_tx == 0x2001FF10, "DMA buffer addresses changed")
    ASSERT(__dma_end <= _stack_bottom, "DMA overlaps stack region")
    ASSERT(_estack == 0x20030000, "unexpected initial stack")
    /DISCARD/ : { *(.ARM.exidx*) *(.ARM.extab*) }
    .ARM.attributes 0 : { *(.ARM.attributes) }
}
