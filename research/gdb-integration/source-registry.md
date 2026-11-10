# Реестр первичных источников

Проверено 85 различных первичных страниц/файлов; способ чтения (web tools или локальное извлечение PDF) указан в карточке. Карточки содержат краткие выдержки и собственные резюме, не полные копии. Документация current/main/master не является version-pinned подтверждением проекта. Несколько страниц одного upstream не считаются независимыми голосами.

| № | Источник и карточка | R-DEBUG-1 | Проверки |
|---|---|---|---|
| 1 | [AAPCS32: стек и сохраняемые регистры](https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst) · [карточка](../notes/hpr-arm-01.md) | 3, 9 | D07, D12 |
| 2 | [AADWARF32: host unwind и Canonical Frame Address](https://github.com/ARM-software/abi-aa/blob/main/aadwarf32/aadwarf32.rst) · [карточка](../notes/hpr-arm-02.md) | 9, 13 | D07, D12, D18 |
| 3 | [AAELF32: Thumb symbols и адреса функций](https://github.com/ARM-software/abi-aa/blob/main/aaelf32/aaelf32.rst) · [карточка](../notes/hpr-arm-03.md) | 3, 7, 10 | D01, D17, D18 |
| 4 | [EHABI32: CANTUNWIND и personality dependencies](https://github.com/ARM-software/abi-aa/blob/main/ehabi32/ehabi32.rst) · [карточка](../notes/hpr-arm-04.md) | 9, 13 | D07, D12, D18 |
| 5 | [llvm-objcopy: raw binary сохраняет образ, а не символы](https://llvm.org/docs/CommandGuide/llvm-objcopy.html) · [карточка](../notes/hpr-arm-05.md) | 7, 13 | D17, D18 |
| 6 | [LLD linker scripts: NOLOAD и SHF_ALLOC](https://lld.llvm.org/ELF/linker_script.html) · [карточка](../notes/hpr-arm-06.md) | 7, 13 | D18 |
| 7 | [GNU as CFI: выбор .debug_frame или .eh_frame](https://sourceware.org/binutils/docs/as/CFI-directives.html) · [карточка](../notes/hpr-arm-07.md) | 9, 13 | D07, D12, D18 |
| 8 | [GNU readelf: frames, decodedline и ARM unwind](https://sourceware.org/binutils/docs/binutils/readelf.html) · [карточка](../notes/hpr-arm-08.md) | 7, 9, 13 | D07, D10, D18 |
| 9 | [LLVM ARMFrameLowering: CFI следует фактическому прологу](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp) · [карточка](../notes/hpr-arm-09.md) | 4, 9 | D07, D12, D15 |
| 10 | [LLVM ARMException: debug CFI и EHABI управляются раздельно](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp) · [карточка](../notes/hpr-arm-10.md) | 4, 9 | D07, D12, D18 |
| 11 | [LLVM 23.1.0: официальный релиз](https://github.com/llvm/llvm-project/releases/tag/llvmorg-23.1.0) · [карточка](../notes/hpr-arm-11.md) | 3, 7 | D18 |
| 12 | [GDB18.1: дата релиза и Windows source paths](https://sourceware.org/gdb/news/) · [карточка](../notes/hpr-arm-12.md) | 3, 6, 8 | D10, D14 |
| 13 | [QEMU11.1: опубликованные maintenance releases](https://www.qemu.org/download/) · [карточка](../notes/hpr-arm-13.md) | 3, 10 | D09 |
| 14 | [Kotlin2.4: официальный release history](https://kotlinlang.org/docs/releases.html) · [карточка](../notes/hpr-arm-14.md) | 3 |  |
| 15 | [GNU ld: VMA и LMA](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html) · [карточка](../notes/hpr-arm-15.md) | 7, 10, 13 | D17, D18 |
| 16 | [GNU ld: NOLOAD не равно non-allocatable](https://sourceware.org/binutils/docs/ld/Output-Section-Type.html) · [карточка](../notes/hpr-arm-16.md) | 7, 13 | D18 |
| 17 | [llvm-readobj: machine-readable ELF inspection](https://llvm.org/docs/CommandGuide/llvm-readobj.html) · [карточка](../notes/hpr-arm-17.md) | 7, 13 | D17, D18 |
| 18 | [LLVM ARMAsmPrinter: Thumb function marking](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMAsmPrinter.cpp) · [карточка](../notes/hpr-arm-18.md) | 4, 9 | D01, D17 |
| 19 | [LLVM release process: main не равен stable](https://llvm.org/docs/HowToReleaseLLVM.html) · [карточка](../notes/hpr-arm-19.md) | 3, 7 | D18 |
| 20 | [Историческое LLVM-обсуждение: unwind flags требуют version check](https://lists.llvm.org/pipermail/llvm-dev/2014-February/070119.html) · [карточка](../notes/hpr-arm-20.md) | 3, 9 | D07, D18 |
| 21 | [AAELF32 2025Q4: stable temporal pin](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst) · [карточка](../notes/hpr-arm-depth-01.md) | 3, 7, 9, 10 | D01, D17, D18 |
| 22 | [ST PM0214: Cortex-M4 reset, MSP, PC и VTOR](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf) · [карточка](../notes/hpr-depth-runtime-01.md) | 3, 10, 13 | D01, D02, D17, D18 |
| 23 | [AADWARF32 2025Q4: датированный контракт debugger CFI](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst) · [карточка](../notes/hpr-gap-arm-01.md) | 9, 13 | D07, D12, D15 |
| 24 | [AAPCS32 2025Q4: stack и register preservation](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst) · [карточка](../notes/hpr-gap-arm-02.md) | 3, 9 | D07, D12 |
| 25 | [EHABI32 2025Q4: purpose и runtime dependencies](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst) · [карточка](../notes/hpr-gap-arm-03.md) | 9, 13 | D07, D12, D18 |
| 26 | [LLVM23.1 ARMException: точный source tag для Debug CFI](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp) · [карточка](../notes/hpr-gap-arm-04.md) | 4, 9 | D07, D12, D18 |
| 27 | [LLVM23.1 DebugInfo C API: Declare и DbgValue records](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h) · [карточка](../notes/hpr-gap-arm-05.md) | 4, 8 | D11, D15, D19 |
| 28 | [LLVM23.1 SourceLevelDebugging: минимальный textual record contract](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md) · [карточка](../notes/hpr-gap-arm-06.md) | 4, 8, 13 | D11, D15, D19 |
| 29 | [RM0090 Rev17: F407 boot alias и MEMRMP](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf) · [карточка](../notes/hpr-gap-runtime-01.md) | 3, 10, 13 | D01, D16, D17 |
| 30 | [GDB qCRC: CRC32 заданного диапазона](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html) · [карточка](../notes/hpr-gap-runtime-02.md) | 7, 10, 13 | D17 |
| 31 | [GDB remote.c: compare-sections LMA и CRC fallback](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c) · [карточка](../notes/hpr-gap-runtime-03.md) | 7, 10, 13 | D17 |
| 32 | [Source Level Debugging with LLVM](https://llvm.org/docs/SourceLevelDebugging.html) · [карточка](../notes/hpr-llvm-01.md) | 4, 8 | D04, D11, D15 |
| 33 | [LLVM Language Reference — specialized debug metadata](https://llvm.org/docs/LangRef.html) · [карточка](../notes/hpr-llvm-02.md) | 5, 8 | D10, D11, D14 |
| 34 | [LLVM migration from intrinsics to debug records](https://llvm.org/docs/RemoveDIsDebugInfo.html) · [карточка](../notes/hpr-llvm-03.md) | 4, 8 | D11, D15, D19 |
| 35 | [LLVM Debug Info Assignment Tracking](https://llvm.org/docs/AssignmentTracking.html) · [карточка](../notes/hpr-llvm-04.md) | 8 | D11, D15, D19 |
| 36 | [How to Update Debug Info — pass author rules and debugify](https://llvm.org/docs/HowToUpdateDebugInfo.html) · [карточка](../notes/hpr-llvm-05.md) | 5, 8, 13 | D02, D10, D15, D19 |
| 37 | [Kaleidoscope chapter 9 — Adding Debug Information](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html) · [карточка](../notes/hpr-llvm-06.md) | 4, 8 | D04, D11, D14 |
| 38 | [llvm-dwarfdump — verify, source and variable coverage options](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html) · [карточка](../notes/hpr-llvm-07.md) | 7, 13 | D02, D10, D11, D18, D19 |
| 39 | [LLVM Key Instructions debug info](https://llvm.org/docs/KeyInstructionsDebugInfo.html) · [карточка](../notes/hpr-llvm-08.md) | 5, 8, 13 | D02, D05, D08 |
| 40 | [LLVM Instruction Referencing for debug info](https://llvm.org/docs/InstrRefDebugInfo.html) · [карточка](../notes/hpr-llvm-09.md) | 8 | D11, D12, D15 |
| 41 | [Clang Users Manual — controlling debug information](https://clang.llvm.org/docs/UsersManual.html) · [карточка](../notes/hpr-llvm-10.md) | 7, 8 | D01, D02, D07, D11 |
| 42 | [DWARF Version 4 — object scopes and location lists](https://dwarfstd.org/doc/DWARF4.pdf) · [карточка](../notes/hpr-llvm-11.md) | 5, 8 | D11, D14, D15 |
| 43 | [DWARF Version 5 — base types and language attributes](https://dwarfstd.org/doc/DWARF5.pdf) · [карточка](../notes/hpr-llvm-12.md) | 7, 8 | D11, D15 |
| 44 | [LLVM DIBuilder class API](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html) · [карточка](../notes/hpr-llvm-13.md) | 4, 8 | D11, D14 |
| 45 | [LLVM DebugInfoMetadata.h — emission-kind model](https://llvm.org/doxygen/DebugInfoMetadata_8h_source.html) · [карточка](../notes/hpr-llvm-14.md) | 7, 8 | D02, D11, D19 |
| 46 | [LLVM IR verifier — debug-record and argument checks](https://llvm.org/doxygen/Verifier_8cpp_source.html) · [карточка](../notes/hpr-llvm-15.md) | 5, 8, 13 | D11, D15, D19 |
| 47 | [LLVM C API — Debug Information](https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html) · [карточка](../notes/hpr-llvm-16.md) | 4, 8 | D11, D15 |
| 48 | [LLVM Debugify.cpp — synthetic and original preservation modes](https://llvm.org/doxygen/Debugify_8cpp_source.html) · [карточка](../notes/hpr-llvm-17.md) | 5, 13 | D10, D15, D19 |
| 49 | [DWARF Language Codes — registration and C99 value](https://dwarfstd.org/languages.html) · [карточка](../notes/hpr-llvm-18.md) | 8 | D11, D19 |
| 50 | [Python subprocess lifecycle](https://docs.python.org/3/library/subprocess.html) · [карточка](../notes/hpr-process-01.md) | 10, 11, 13 | D19, D20 |
| 51 | [Java Process streams and wait](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html) · [карточка](../notes/hpr-process-02.md) | 10, 11, 13 | D19, D20 |
| 52 | [Java ProcessHandle identity and descendants](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html) · [карточка](../notes/hpr-process-03.md) | 10, 11, 13 | D19, D20 |
| 53 | [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) · [карточка](../notes/hpr-root-01.md) | 5 | D10 |
| 54 | [ANTLR Token API](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html) · [карточка](../notes/hpr-root-02.md) | 5 | D10 |
| 55 | [ANTLR CharStreams constructors](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html) · [карточка](../notes/hpr-root-03.md) | 5 | D10 |
| 56 | [Kotlin characters and Unicode](https://kotlinlang.org/docs/characters.html) · [карточка](../notes/hpr-root-04.md) | 5 | D10 |
| 57 | [Kotlin immutable strings and newline transformations](https://kotlinlang.org/docs/strings.html) · [карточка](../notes/hpr-root-05.md) | 5 | D10 |
| 58 | [GDB source search and substitution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html) · [карточка](../notes/hpr-root-06.md) | 6 | D10 |
| 59 | [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html) · [карточка](../notes/hpr-root-07.md) | 8 | D11, D14 |
| 60 | [GDB supported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Supported-Languages.html) · [карточка](../notes/hpr-root-08.md) | 8 | D11 |
| 61 | [GDB working language selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html) · [карточка](../notes/hpr-root-09.md) | 8 | D11 |
| 62 | [GDB symbol and scope inspection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html) · [карточка](../notes/hpr-root-10.md) | 8, 13 | D11, D14 |
| 63 | [GDB automatic language inference](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html) · [карточка](../notes/hpr-root-11.md) | 8 | D11 |
| 64 | [GDB/MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) · [карточка](../notes/hpr-runtime-01.md) | 11 | D19, D20 |
| 65 | [GDB/MI Result Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html) · [карточка](../notes/hpr-runtime-02.md) | 11 | D03, D19 |
| 66 | [GDB/MI Async Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html) · [карточка](../notes/hpr-runtime-03.md) | 11, 13 | D02, D06, D19 |
| 67 | [GDB/MI Program Execution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html) · [карточка](../notes/hpr-runtime-04.md) | 9, 11, 13 | D03, D04, D05, D06, D09 |
| 68 | [GDB/MI Input Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html) · [карточка](../notes/hpr-runtime-05.md) | 10, 11 | D10, D19 |
| 69 | [GDB Events in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html) · [карточка](../notes/hpr-runtime-06.md) | 11, 13 | D02, D06, D19 |
| 70 | [GDB Frames in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html) · [карточка](../notes/hpr-runtime-07.md) | 8, 9, 11, 13 | D07, D11, D12, D15 |
| 71 | [GDB Continuing and Stepping](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Continuing-and-Stepping.html) · [карточка](../notes/hpr-runtime-08.md) | 5, 9, 13 | D03, D04, D05, D06, D08, D09 |
| 72 | [GDB Setting Breakpoints](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html) · [карточка](../notes/hpr-runtime-09.md) | 10, 11, 13 | D01, D02, D05, D06, D19 |
| 73 | [GDB Commands to Specify Files](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html) · [карточка](../notes/hpr-runtime-10.md) | 7, 10 | D17, D19 |
| 74 | [GDB Auto-loading Safe Path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html) · [карточка](../notes/hpr-runtime-11.md) | 10 | D19, D20 |
| 75 | [OpenOCD GDB Integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html) · [карточка](../notes/hpr-runtime-12.md) | 3, 10, 13 | D01, D16, D17 |
| 76 | [OpenOCD Target Events](https://openocd.org/doc/html/CPU-Configuration.html) · [карточка](../notes/hpr-runtime-13.md) | 10, 11 | D16, D19 |
| 77 | [OpenOCD Server Configuration](https://openocd.org/doc-release/html/Server-Configuration.html) · [карточка](../notes/hpr-runtime-14.md) | 10 | D01, D16, D19 |
| 78 | [OpenOCD Reset Configuration](https://openocd.org/doc/html/Reset-Configuration.html) · [карточка](../notes/hpr-runtime-15.md) | 3, 10 | D16, D19 |
| 79 | [QEMU GDB Usage](https://www.qemu.org/docs/master/system/gdb.html) · [карточка](../notes/hpr-runtime-16.md) | 10, 13 | D01, D02, D19 |
| 80 | [QEMU Generic Loader](https://www.qemu.org/docs/master/system/generic-loader.html) · [карточка](../notes/hpr-runtime-17.md) | 7, 10 | D17, D18 |
| 81 | [QEMU STM32 Machines](https://www.qemu.org/docs/master/system/arm/stm32.html) · [карточка](../notes/hpr-runtime-18.md) | 3, 10, 13 | D18, D19 |
| 82 | [GDB Connecting to Remote Targets](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html) · [карточка](../notes/hpr-runtime-19.md) | 10 | D16, D17, D19 |
| 83 | [GDB Examining Memory and Comparing Sections](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Memory.html) · [карточка](../notes/hpr-runtime-20.md) | 7, 10, 13 | D17 |
| 84 | [GDB Breakpoints in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Breakpoints-In-Python.html) · [карточка](../notes/hpr-runtime-21.md) | 11, 13 | D01, D02, D19 |
| 85 | [GDB MI Asynchronous and Non-stop Modes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html) · [карточка](../notes/hpr-runtime-22.md) | 10, 11, 13 | D03, D19, D20 |

## Недоступные варианты

Эти попытки не учитываются как прочитанные источники. При наличии замены она указана в batch manifest.

- {"url": "https://refspecs.linuxfoundation.org/elf/gabi4+/ch5.pheader.html", "reason": "Anubis access denied; not counted"}
- {"url": "https://github.com/llvm/llvm-project/blob/main/llvm/test/DebugInfo/ARM/debug-frame.ll", "reason": "cache miss; guessed test path not counted"}
- {"url": "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp", "reason": "cache miss; current main is read, exact version remains open"}
- {"url": "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/Target/ARM/ARMFrameLowering.cpp", "reason": "cache miss; current main is read, exact version remains open"}
- {"url": "https://github.com/llvm/llvm-project/blob/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp", "reason": "web cache miss; same pinned raw file later read by HTTPS200"}
- {"url": "https://github.com/llvm/llvm-project/blob/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h", "reason": "web cache miss; same pinned raw file later read by HTTPS200"}
- {"url": "https://github.com/llvm/llvm-project/blob/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.rst", "reason": "web cache miss; actual pinned path uses.md"}
- {"url": "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.rst", "reason": "HTTP404; documented path correction to.md"}
- {"url": "https://github.com/llvm/llvm-project/tree/llvmorg-23.1.0/llvm/test/Assembler", "reason": "web cache miss; no parser tests counted"}
- {"url": "https://github.com/llvm/llvm-project/commit/ea7d852", "reason": "web cache miss; full SHA not inferred from abbreviation"}
- {"url": "https://sourceware.org/git/?p=binutils-gdb.git;a=blob_plain;f=gdb/target.c;hb=HEAD", "reason": "web-tool URL inaccessible", "replacement": "pinned GNU googlesource remote.c"}
- {"url": "https://raw.githubusercontent.com/bminor/binutils-gdb/master/gdb/target.c", "reason": "HTTP404", "replacement": "pinned GNU googlesource remote.c"}
- {"url": "https://raw.githubusercontent.com/bminor/binutils-gdb/master/gdb/target.cpp", "reason": "web-tool cache miss", "replacement": "pinned GNU googlesource remote.c"}
- {"url": "https://llvm.org/docs/DebuggingTools.html", "reason": "web fetch cache miss; not counted"}
- {"url": "https://llvm.org/docs/DebugInfoAssignmentTracking.html", "reason": "unavailable obsolete seed; replaced by AssignmentTracking.html"}
- {"url": "https://llvm.org/docs/Debugify.html", "reason": "unavailable standalone seed; use HowToUpdateDebugInfo.html and Debugify.cpp"}
- {"url": "https://www.llvm.org/doxygen/Debugify_8cpp_source.html", "reason": "www endpoint inaccessible; canonical llvm.org endpoint read"}
- {"url": "https://raw.githubusercontent.com/llvm/llvm-project/main/debuginfo-tests/dexter/README.md", "reason": "cache miss; not counted"}
- {"url": "https://github.com/llvm/llvm-project/blob/main/debuginfo-tests/dexter/README.md", "reason": "404; not counted"}
- {"url": "https://sourceware.org/gdb/current/onlinedocs/gdb.html/Program-Variables.html", "reason": "web tool inaccessible; not counted"}
- {"url": "https://openocd.org/doc/html/Server-Configuration.html", "reason": "503 on open; successful release-manual fallback counted instead"}
