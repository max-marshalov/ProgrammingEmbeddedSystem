/*
 * clab.ld — профиль ITMO.cLab.
 *
 * Образ грузится сервисом в ОЗУ и запускается с таблицы векторов,
 * которая обязана быть ПЕРВОЙ в бинарном файле. Отсюда и размещение.
 *
 * Отличие от qemu.ld и flash.ld — только ORIGIN/LENGTH памяти, ради
 * которых пришлось завести три файла (H12).
 */

ENTRY(Reset_Handler)

MEMORY
{
    /* CCM: не используется для кода и данных, только под трассу.
       Адреса буферов заданы абсолютно в clab_trace.h, поэтому здесь
       секций в CCM нет намеренно. */
    CCMRAM (xrw) : ORIGIN = 0x10000000, LENGTH = 64K

    /* Весь образ живёт здесь. Начало 0x2000D000 — это не произвольное
       число: первые 0xD000 байт ОЗУ заняты загрузчиком cLab, и
       VECT_TAB_OFFSET в эталоне равен именно 0xD000. */
    RAM (xrw) : ORIGIN = 0x2000D000, LENGTH = 76K

    /* Не используется в этом профиле, но нужно для сборочных
       сценариев и для единообразия с flash.ld. */
    FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 1024K
}

_min_heap_size = 0x200;  /* как в эталоне */
_min_stack_size = 0x400; /* как в эталоне */

_estack = ORIGIN(RAM) + LENGTH(RAM);

/*
 * Внимание: 0x20020000 выше физического конца SRAM1+SRAM2
 * (0x2001C000 для F407VG). Стек растёт вниз, поэтому это работает,
 * но верхние 16K области недостижимы. Учитывается в пробе 07 (H10).
 */

SECTIONS
{
    /* Таблица векторов ПЕРВОЙ — загрузчик берёт отсюда SP и PC. */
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

    /* Загрузка и выполнение .data по одному адресу, поэтому копирования
       из другого места не будет: _sidata == _sdata. Стартап всё равно
       выполняет цикл копирования — он корректен и для обоих случаев. */
    _sidata = LOADADDR(.data);

    .data :
    {
        . = ALIGN(4);
        _sdata = .;
        *(.data .data.*)
        . = ALIGN(4);
        _edata = .;
    } > RAM

    /*
     * Границы образа. Проба 07 печатает __image_end - __image_start,
     * чтобы сверить размер с запасом в области загрузки (H10).
     * Это точнее, чем чтение размера файла снаружи: загрузчик
     * получает ровно эти байты, а .bss в образ не входит вовсе.
     */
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

    /*
     * NOLOAD обязателен: без него llvm-objcopy -O binary дописывает
     * в образ 0x200 + 0x400 нулевых байт резерва кучи и стека.
     * Наблюдалось при первой сборке — 1536 байт чистого мусора в .bin.
     */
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