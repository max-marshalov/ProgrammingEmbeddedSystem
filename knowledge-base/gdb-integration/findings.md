# GDB integration: documentary findings

Checked 2026-10-29; these are source-backed findings, not hardware measurements.

1. LLVM metadata/records describe source objects; backend transforms determine final variable locations. [LLVM](https://llvm.org/docs/SourceLevelDebugging.html).
2. ANTLR CodePointCharStream indices are not UTF-8 byte offsets. [ANTLR](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html).
3. Raw BIN is not the ordinary DWARF/symbol container; keep same-build ELF. [objcopy](https://www.sourceware.org/binutils/docs/binutils/objcopy.html).
4. OpenOCD connect hooks can affect attach behavior. [Target events](https://openocd.org/doc/html/CPU-Configuration.html).
5. Unsupported-language GDB support is limited; DWARF does not implement Luch expressions. [GDB](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html).
6. Command results and asynchronous execution/stop state are distinct. [GDB MI](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html).
7. QEMU has specific STM32 models and a gdbstub; it does not prove real probe/board behavior. [QEMU](https://www.qemu.org/docs/master/system/arm/stm32.html).

[Source cards](../../research/notes/gdb-integration-review-2026-10-29.md). [Planned application R-DEBUG-1](../../specs/2026-10-29-gdb-integration.md).

## Expanded research, resumed 2026-11-10

- Arm32 debugger CFI obligation pinned to [AADWARF32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst), distinct from runtime EHABI. Actual finalCFI/caller-values remain untested.
- Minimal LLVM23 declare/value contract verified in [tagged header](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h); binding/parser/codegen execution not established by source reading.
- [qCRC](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html) isCRC32; [pinned compare-sections implementation](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c) comparesLMA and may useCRC. Strict byte-readback needs its own wire/cache/shadow and executingVMA evidence.
- F407 boot/remap: preservedRM0090Rev17, pp69–70/289–290, [provenance](../../research/notes/hpr-gap-runtime-01.md). Board wiring and liveMSP/PC/VTOR remain unknown.
- Same-block initializer binding is unresolved by source language snapshot; debug emitter must follow an approved semantic contract. C99 scalar profile must test valid identifiers `auto`/`long` rather than silently rename them.
- MI async stop generally tokenless; proposed generation/context bookkeeping is tooling design, not a token guaranteed byGDB. Register pending action before send and invalidate frames after resume.
- LocalC/Clang22 objects and Pythoncoordinate model are controls only; noD-ID PASS forLuch. Details and allsource links: [supporting package](../../research/gdb-integration/README.md).

## Контроль QEMU, 2026-12-07

- На `main@59afcbd` штатный ELF пятистрочной программы содержал строки `startup.c`. После ручной разметки IR одной функции и сборки тем же `FirmwareBuilder` GDB остановился на `main.luch:3` со значением `count = 7`. Один `next` дал строку 4 и значение 8. Проверено на LLVM 23.1.6, QEMU 6.2.0, gdb-multiarch 12.1. [Воспроизводимый опыт](../../experiments/luch-gdb-lines/README.md)
- `llvm-dwarfdump --verify` принимает отдельный объект Luch с метаданными. Оба конечных ELF в этом опыте дают 16 ошибок вложенности диапазонов DIE и 14 пересечений. Причину предстоит локализовать по стадиям линковки. [Измерение и границы результата](../../experiments/luch-gdb-lines/README.md)

В реализации от 7 декабря 2026 года причина локализована в релокациях DWARF после сборки мусора секций в LLD. Явные tombstones для удалённого кода устранили ошибки проверки. Для Tetris GDB и адаптер VS Code на реальном QEMU подтвердили останов на строке 29, шаг к строке 30 и чтение `static`. Отладочная CFI `Reset_Handler` помечает LR как неопределённый и завершает стек на входе в прошивку. [Результаты](../../compiler/test-runs/2026-12-07-luch-debugger.md)
