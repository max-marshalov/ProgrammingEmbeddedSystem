SECTIONS {
    .rtos_live (NOLOAD) : ALIGN(8) { KEEP(*(.rtos_live)) } > RAM
} INSERT BEFORE .bss;
