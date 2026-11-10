# Evidence digest

Claims refer to short, actually read primary-source excerpts. Quoted support is repeated only from the source card/claim file; no invented quotations.

### Atomic item: Q1

- AAPCS32 requires double-word stack alignment at public interfaces and preservation of its designated callee-saved registers. ([hpr-arm-01](https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst))
  > SP mod 8 = 0.
- AAELF32 distinguishes Thumb symbol values with bit zero set from instruction addresses used for relocation. ([hpr-arm-03](https://github.com/ARM-software/abi-aa/blob/main/aaelf32/aaelf32.rst))
  > its value is the address of the instruction with bit zero set
- LLVM23.1.0 has an official signed release tag and release packages. ([hpr-arm-11](https://github.com/llvm/llvm-project/releases/tag/llvmorg-23.1.0))
  > LLVM 23.1.0 Release
- GDB18.1 was released on 2026-09-25; release notes describe Windows path and shadowing display changes. ([hpr-arm-12](https://sourceware.org/gdb/news/))
  > September 25th, 2026: GDB 18.1 Released!
- QEMU download page lists version11.1.3 dated 2026-10-28. ([hpr-arm-13](https://www.qemu.org/download/))
  > 11.1.3
- Kotlin2.4 release line and 2.4.21 are documented official releases before the research date. ([hpr-arm-14](https://kotlinlang.org/docs/releases.html))
  > 2.4.21 Released: October 8, 2026
- LLVM ARMAsmPrinter emits Thumb function marking as part of ordinary backend function-label generation. ([hpr-arm-18](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMAsmPrinter.cpp))
  > TS.emitThumbFunc(CurrentFnSym);
- LLVM distinguishes main development versions, release branches and final release tags. ([hpr-arm-19](https://llvm.org/docs/HowToReleaseLLVM.html))
  > LLVM is released on a time-based schedule
- AAELF32 release2025Q4 dated2026-01-23 defines Thumb STT_FUNC symbol values with bit zero set; main currently carries a later issue date and is not the selected normative version. ([hpr-arm-depth-01](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst))
- The GDB build must know the CPU target used with OpenOCD. ([hpr-runtime-12](https://openocd.org/doc/html/GDB-and-OpenOCD.html))
  > built to know about the target CPU
- Reset configuration may differ for each system configuration. ([hpr-runtime-15](https://openocd.org/doc/html/Reset-Configuration.html))
  > Every system configuration may require a different reset configuration.
- QEMU netduinoplus2 models STM32F405RGT6. ([hpr-runtime-18](https://www.qemu.org/docs/master/system/arm/stm32.html))
  > STM32F405RGT6 microcontroller

### Atomic item: Q2

- Input is a series of Unicode code points rather than UTF-16 units; stream offsets therefore cannot be copied into UTF-8 byte spans. Build a mapping using the actual stream implementation. ([hpr-root-01](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html))
  > Unicode code points, instead of a series of UTF-16 code units.
- Token start/stop are character-stream indices, the stop denotes the last character, and optional indices may be -1. Half-open spans need conversion and explicit handling of synthetic/EOF tokens. ([hpr-root-02](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html))
  > The last character index of the token.
- The modern stream constructors support non-BMP Unicode and explicit decoding error handling. Select one decoding/stream policy and retain immutable original bytes; do not mix legacy and code-point index conventions. ([hpr-root-03](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html))
  > The motivation was to support Unicode code points > U+FFFF.
- Kotlin Char is a UTF-16 code unit; a supplementary Unicode character occupies two Char values. A code-point offset can therefore differ from Kotlin String indexing and encoded UTF-8 byte offsets. ([hpr-root-04](https://kotlinlang.org/docs/characters.html))
  > The `Char` type represents a single character as a UTF-16 code unit.
- String contents are immutable, while trimIndent/trimMargin create a transformed string and normalize its newline separators. Compiler source loading must avoid applying such transformations after source offsets have been calculated. ([hpr-root-05](https://kotlinlang.org/docs/strings.html))
  > the resulting string uses only newline
- GDB searches recorded paths and configured source directories; substitution rewrites recorded directory prefixes. This locates sources but does not attest that their contents match compilation. Preserve full logical paths and test moved trees. ([hpr-root-06](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html))
  > GDB has a list of directories to search for source files

### Atomic item: Q3

- llvmorg23.1.0 ARMException separately emits Debug CFI and EHABI CantUnwind/personality behavior. ([hpr-gap-arm-04](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp))
- llvmorg23.1.0 exposes C APIs for Declare/DbgValue record insertion with the new-debug-format precondition. ([hpr-gap-arm-05](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h))
- llvmorg23.1.0 documents declare/value record syntax and prohibits mixing debug records with legacy intrinsics within one module. ([hpr-gap-arm-06](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md))
- Debug records и legacy debug intrinsics нельзя смешивать внутри одного LLVM module. ([hpr-llvm-01](https://llvm.org/docs/SourceLevelDebugging.html))
  > these two models must never be mixed
- Физическое положение переменной меняется после backend transforms; frontend не назначает окончательные регистры. ([hpr-llvm-01](https://llvm.org/docs/SourceLevelDebugging.html))
- DILocation обязан ссылаться на допустимый lexical block или subprogram scope. ([hpr-llvm-02](https://llvm.org/docs/LangRef.html))
  > The `scope:` field is mandatory
- DIBasicType задаёт размер и encoding примитивного исходного типа, включая boolean. ([hpr-llvm-02](https://llvm.org/docs/LangRef.html))
- Debug records не являются обычными IR instructions; обход и вставка должны учитывать новый формат. ([hpr-llvm-03](https://llvm.org/docs/RemoveDIsDebugInfo.html))
- Текстовый IR и binding API требуют проверки against установленной версии LLVM. ([hpr-llvm-03](https://llvm.org/docs/RemoveDIsDebugInfo.html))
- Проход declare-to-assign не подразумевается при произвольном запуске opt. ([hpr-llvm-04](https://llvm.org/docs/AssignmentTracking.html))
  > `opt` will not run the pass unless asked
- DIAssignID связывает assignment record с store-like instruction и помогает отслеживанию locations. ([hpr-llvm-04](https://llvm.org/docs/AssignmentTracking.html))
- Обычный check-debugify требует synthetic DI и пропускает модули с существующей debug info. ([hpr-llvm-05](https://llvm.org/docs/HowToUpdateDebugInfo.html))
  > modules with existing DI will be skipped
- При отсутствии однозначного source origin debug location иногда необходимо намеренно удалить, а не выдумывать. ([hpr-llvm-05](https://llvm.org/docs/HowToUpdateDebugInfo.html))
- Ранний debug profile без оптимизаций упрощает проверку source positions и values. ([hpr-llvm-06](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html))
  > we’re going to avoid optimization
- DIBuilder tutorial является механизмом примера, а не готовым ABI/layout контрактом языка «луч». ([hpr-llvm-06](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html))
- --verify проверяет структуру DWARF, связи DIE и диапазоны. ([hpr-llvm-07](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html))
  > Verify the structure of the DWARF information
- Проверка metadata structure сама по себе не является runtime-приёмкой GDB. ([hpr-llvm-07](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html))
- is_stmt отмечает рекомендуемые остановки и не эквивалентен любому наличию source location. ([hpr-llvm-08](https://llvm.org/docs/KeyInstructionsDebugInfo.html))
  > O0 isn’t a key use-case
- Key Instructions требует отдельных metadata fields и поддержки frontend; его нельзя считать включённым автоматически. ([hpr-llvm-08](https://llvm.org/docs/KeyInstructionsDebugInfo.html))
- Нельзя сохранять frontend-предположение о конечном аппаратном регистре после register allocation. ([hpr-llvm-09](https://llvm.org/docs/InstrRefDebugInfo.html))
  > the variable location is safely dropped
- Если backend потерял достоверное location, корректнее сообщить недоступность, чем показывать старое значение. ([hpr-llvm-09](https://llvm.org/docs/InstrRefDebugInfo.html))
- Clang gline-tables-only поддерживает function/file/line stack traces без описаний locals и parameters. ([hpr-llvm-10](https://clang.llvm.org/docs/UsersManual.html))
  > Generate line number tables only.
- Название LLVM emission mode не заменяет проверку фактических возможностей P0/P1. ([hpr-llvm-10](https://clang.llvm.org/docs/UsersManual.html))
- DWARF base type encoding и storage size должны соответствовать реальному исходному типу. ([hpr-llvm-12](https://dwarfstd.org/doc/DWARF5.pdf))
  > A base type entry has a DW_AT_encoding attribute
- DWARF5 format features нельзя требовать от выбранного DWARF4-профиля. ([hpr-llvm-12](https://dwarfstd.org/doc/DWARF5.pdf))
- DIBuilder.finalize достраивает отложенные debug descriptors. ([hpr-llvm-13](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html))
  > Construct any deferred debug info descriptors.
- createLexicalBlock принимает родительский scope, source file и coordinates. ([hpr-llvm-13](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html))
- DICompileUnit различает несколько debug emission modes. ([hpr-llvm-14](https://llvm.org/doxygen/DebugInfoMetadata_8h_source.html))
- API current DebugInfoMetadata.h нельзя автоматически считать API проектной версии LLVM. ([hpr-llvm-14](https://llvm.org/doxygen/DebugInfoMetadata_8h_source.html))
- Verifier проверяет конфликтующие debug descriptors одного аргумента. ([hpr-llvm-15](https://llvm.org/doxygen/Verifier_8cpp_source.html))
  > conflicting debug info for argument
- Отсутствие структурной ошибки не доказывает правильность source value на целевой машине. ([hpr-llvm-15](https://llvm.org/doxygen/Verifier_8cpp_source.html))
- Новые C API insertion functions имеют предусловие new debug format. ([hpr-llvm-16](https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html))
  > Only use in "new debug format"
- Bindings должны обеспечивать поддержанную версию debug record APIs либо использовать проверенный textual IR. ([hpr-llvm-16](https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html))
- Debugify имеет synthetic и original modes с разными целями проверки. ([hpr-llvm-17](https://llvm.org/doxygen/Debugify_8cpp_source.html))
  > The `synthetic` mode is default one.
- Debugify нельзя считать заменой пользовательским GDB expectations и source fixtures. ([hpr-llvm-17](https://llvm.org/doxygen/Debugify_8cpp_source.html))
- DWARF language codes являются реестром, новые значения можно запрашивать официально. ([hpr-llvm-18](https://dwarfstd.org/languages.html))
  > new language codes may be added
- Наличие DW_LANG_C99 в реестре не доказывает полную C-совместимость собственного языка. ([hpr-llvm-18](https://dwarfstd.org/languages.html))

### Atomic item: Q4

- DW_AT_start_scope допускает начало области объекта внутри lexical block. ([hpr-llvm-11](https://dwarfstd.org/doc/DWARF4.pdf))
  > The scope of a variable may begin somewhere
- Location lists описывают объект, чьё местоположение меняется во время жизни. ([hpr-llvm-11](https://dwarfstd.org/doc/DWARF4.pdf))
- GDB offers minimal for unsupported source languages. This provides limited debugger expression facilities, not the language's own semantics. A new DWARF tag or source suffix does not create a Luch expression parser. ([hpr-root-07](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html))
  > a pseudo-language, called `minimal`
- The documented language list does not include Luch. The source-debugging compatibility profile must promise only tested scalar names/types and explicitly describe the expression syntax actually accepted by GDB. ([hpr-root-08](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Supported-Languages.html))
  > The following sections detail to what degree each source language is supported by GDB.
- Selecting a working language manually prevents automatic per-frame selection. The same expression text can have different meaning in different languages; setting C is a compatibility decision with documented limits, not a semantic translation. ([hpr-root-09](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html))
  > Setting the language manually prevents GDB from updating the working language automatically.
- GDB can inspect variable types, symbol locations and lexical scopes; file-qualified names may require quoting. Test these facilities alongside values so a same-named global cannot accidentally satisfy an assertion about a local. ([hpr-root-10](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html))
  > List all the variables local to the lexical scope
- Automatic mode normally selects the language recorded for the current frame, while unknown file/frame situations can retain a previous language with a warning. Tests must inspect the actual selected language instead of inferring it from the .luch suffix. ([hpr-root-11](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html))
  > GDB sets the working language to the language recorded for the function in that frame.

### Atomic item: Q5

- AADWARF32 requires .debug_frame for debugger unwinding and defines CFA as the caller call-site SP. ([hpr-arm-02](https://github.com/ARM-software/abi-aa/blob/main/aadwarf32/aadwarf32.rst))
  > producers must always generate .debug_frame sections
- EXIDX_CANTUNWIND denotes frames that cannot be unwound; EHABI personality references create explicit link dependencies. ([hpr-arm-04](https://github.com/ARM-software/abi-aa/blob/main/ehabi32/ehabi32.rst))
  > associated frames cannot be unwound
- GNU as can select .debug_frame using .cfi_sections; its documented default is .eh_frame. ([hpr-arm-07](https://sourceware.org/binutils/docs/as/CFI-directives.html))
  > The default if this directive is not used is .cfi_sections .eh_frame.
- readelf provides separate inspection modes for ELF headers, architecture attributes, unwind and DWARF frame information. ([hpr-arm-08](https://sourceware.org/binutils/docs/binutils/readelf.html))
  > --debug-dump=frames
- ARMFrameLowering derives CFI from finalized prologue instructions and actual saved-register/frame layout. ([hpr-arm-09](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp))
  > recording where each register ended up
- ARMException separately emits debug CFI and may emit EHABI CantUnwind when no unwind entry/personality is required. ([hpr-arm-10](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp))
  > ATS.emitCantUnwind();
- Release2025Q4 AADWARF32 retains the debugger .debug_frame obligation, caller-SP CFA definition and producer/consumer CIE rules. ([hpr-gap-arm-01](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst))
- Release2025Q4 AAPCS32 defines public-interface SP alignment and callee-saved register obligations while frame-chain policy remains platform-specific. ([hpr-gap-arm-02](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst))
- Release2025Q4 EHABI32 separates runtime exception propagation from debugger observation and retains CANTUNWIND/personality-dependency semantics. ([hpr-gap-arm-03](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst))
- -exec-return changes the current function context without executing the inferior. ([hpr-runtime-04](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html))
  > Doesn’t execute the inferior.
- A GDB Python Frame object is valid only while its corresponding inferior frame exists. ([hpr-runtime-07](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html))
  > only valid while its corresponding frame exists
- GDB stepi executes one machine instruction and then stops. ([hpr-runtime-08](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Continuing-and-Stepping.html))
  > Execute one machine instruction, then stop

### Atomic item: Q6

- llvm-objcopy binary output discards symbol and relocation information and produces the loadable memory image. ([hpr-arm-05](https://llvm.org/docs/CommandGuide/llvm-objcopy.html))
  > Symbols and relocation information will be discarded.
- LLD implements NOLOAD as SHT_NOBITS and distinguishes it from non-allocatable output section types. ([hpr-arm-06](https://lld.llvm.org/ELF/linker_script.html))
  > NOLOAD: set sh_type to SHT_NOBITS.
- A linker section has distinct VMA and LMA and startup may copy initialized data between them. ([hpr-arm-15](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html))
  > Every section has a virtual address (VMA) and a load address (LMA)
- GNU ld distinguishes not-loadable NOLOAD sections from non-allocatable legacy section types. ([hpr-arm-16](https://sourceware.org/binutils/docs/ld/Output-Section-Type.html))
  > The section should be marked as not loadable
- llvm-readobj supports ELF JSON-style structural output and distinct unwind/ARM-attribute inspection. ([hpr-arm-17](https://llvm.org/docs/CommandGuide/llvm-readobj.html))
  > Display unwind information.
- GDB qCRC asks a remote stub for IEEE802.3 CRC32 of an address/length block; a CRC match is not full byte capture or cryptographic firmware attestation. ([hpr-gap-runtime-02](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html))
  > Compute the CRC checksum of a block of memory using CRC-32 defined in IEEE 802.3.
- Pinned GDB remote.c implements qCRC verification with simple_verify_memory fallback; compare-sections selects nonempty SEC_LOAD sections, optionally SEC_READONLY, and verifies their LMA ranges. ([hpr-gap-runtime-03](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c))
- The symbol-file command reads symbol table information from the host file. ([hpr-runtime-10](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html))
  > Read symbol table information from file
- Without cpu-num, QEMU generic file loading does not set a CPU PC. ([hpr-runtime-17](https://www.qemu.org/docs/master/system/generic-loader.html))
  > and no CPU will have its PC set.
- GDB compare-sections -r compares all loadable read-only sections with target memory. ([hpr-runtime-20](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Memory.html))
  > compares all loadable read-only sections.

### Atomic item: Q7

- Cortex-M4 reset loads the MSP from the first vector word; loading only PC does not establish the full reset state. ([hpr-depth-runtime-01](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf))
  > the processor loads the MSP
- RM0090 Rev17 §§2.4/9.2.1 defines F407 boot alias selection, initial stack/reset-vector fetch at0/4 and software MEM_MODE remapping of Flash, system Flash, FSMC or SRAM1 at address0. ([hpr-gap-runtime-01](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf))
- MI command tokens are sequences of digits. ([hpr-runtime-05](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html))
  > any sequence of digits
- Hardware breakpoints have finite target resources. ([hpr-runtime-09](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html))
  > limited number of breakpoints
- GDB safe-path controls trusted directories for automatically loaded scripts. ([hpr-runtime-11](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html))
  > directories trusted for loading files
- OpenOCD gdb-attach target event fires when GDB connects. ([hpr-runtime-13](https://openocd.org/doc/html/CPU-Configuration.html))
  > When GDB connects.
- The OpenOCD release manual says GDB memory-map support is enabled by default. ([hpr-runtime-14](https://openocd.org/doc-release/html/Server-Configuration.html))
  > Default behaviour is enable.
- QEMU -S prevents guest execution until resumed through GDB. ([hpr-runtime-16](https://www.qemu.org/docs/master/system/gdb.html))
  > will make QEMU not start the guest
- GDB target remote does not support the run command. ([hpr-runtime-19](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html))
  > The run command is not supported.
- MI asynchronous preference should be selected before running or attaching. ([hpr-runtime-22](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html))
  > before either running the executable or attaching

### Atomic item: Q8

- The high-level run API supports argv, captured streams and timeout handling; lower-level Popen requires explicit cleanup. Closing or timing out one subprocess is not a general guarantee about its descendants. Runner design needs bounded waits and ownership-aware teardown. ([hpr-process-01](https://docs.python.org/3/library/subprocess.html))
  > If the timeout expires, the child process will be killed and waited for.
- JVM Process streams can deadlock when input/output is not drained promptly. Losing the Process object does not terminate the child. A Kotlin/JVM runner needs concurrent stream readers, deadlines and explicit shutdown of its own processes. ([hpr-process-02](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html))
  > failure to promptly write the input stream or read the output stream
- Process descendants and liveness are snapshots; PID values can be reused and the underlying state changes asynchronously. Cleanup must track ownership and handles, rather than kill every process with a matching executable name. ([hpr-process-03](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html))
  > Race conditions can exist between checking the status of a process and acting upon it.
- Async MI events generally omit command tokens and should be treated as target state changes. ([hpr-runtime-01](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html))
  > it is generally omitted.
- The result record ^running is equivalent to ^done; it is not a stop notification. ([hpr-runtime-02](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html))
  > This result record is equivalent to
- GDB may emit several *running notifications for one execution command. ([hpr-runtime-03](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html))
  > may emit this notification several times
- Python StopEvent.details uses the same keys and values as the corresponding MI output. ([hpr-runtime-06](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html))
  > identical to the corresponding MI output
- A GDB Python temporary breakpoint is deleted after being hit. ([hpr-runtime-21](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Breakpoints-In-Python.html))
  > Temporary breakpoints are deleted after they have been hit.

### Atomic item: Q9

- readelf provides separate inspection modes for ELF headers, architecture attributes, unwind and DWARF frame information. ([hpr-arm-08](https://sourceware.org/binutils/docs/binutils/readelf.html))
  > --debug-dump=frames
- llvm-readobj supports ELF JSON-style structural output and distinct unwind/ARM-attribute inspection. ([hpr-arm-17](https://llvm.org/docs/CommandGuide/llvm-readobj.html))
  > Display unwind information.
- Обычный check-debugify требует synthetic DI и пропускает модули с существующей debug info. ([hpr-llvm-05](https://llvm.org/docs/HowToUpdateDebugInfo.html))
  > modules with existing DI will be skipped
- --verify проверяет структуру DWARF, связи DIE и диапазоны. ([hpr-llvm-07](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html))
  > Verify the structure of the DWARF information
- Verifier проверяет конфликтующие debug descriptors одного аргумента. ([hpr-llvm-15](https://llvm.org/doxygen/Verifier_8cpp_source.html))
  > conflicting debug info for argument
- JVM Process streams can deadlock when input/output is not drained promptly. Losing the Process object does not terminate the child. A Kotlin/JVM runner needs concurrent stream readers, deadlines and explicit shutdown of its own processes. ([hpr-process-02](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html))
  > failure to promptly write the input stream or read the output stream
- Process descendants and liveness are snapshots; PID values can be reused and the underlying state changes asynchronously. Cleanup must track ownership and handles, rather than kill every process with a matching executable name. ([hpr-process-03](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html))
  > Race conditions can exist between checking the status of a process and acting upon it.
- GDB may emit several *running notifications for one execution command. ([hpr-runtime-03](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html))
  > may emit this notification several times
- A GDB Python Frame object is valid only while its corresponding inferior frame exists. ([hpr-runtime-07](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html))
  > only valid while its corresponding frame exists
- OpenOCD gdb-attach target event fires when GDB connects. ([hpr-runtime-13](https://openocd.org/doc/html/CPU-Configuration.html))
  > When GDB connects.

### Contested interpretations

These are scoped design tensions, not independent experts voting against each other.

- **Does existing EHABI data substitute for debugger CFI?**
  - Existing .ARM.exidx might appear sufficient for stack unwinding Sources: project R-DEBUG-1 before research.
  - AADWARF32 requires .debug_frame; EHABI CANTUNWIND is not a usable recipe Sources: hpr-arm-02, hpr-arm-04, hpr-arm-10.
  - Scope: Different purposes, not contradictory standards; the disputed assumption is the project interpretation
- **Which #dbg_assign example matches the chosen LLVM parser?**
  - SourceLevelDebugging shows one argument ordering Sources: hpr-llvm-01.
  - AssignmentTracking presents a different ordering Sources: hpr-llvm-04.
  - Scope: Apparent documentation mismatch; not an independently reproduced LLVM23 defect
- **Can old probe limitations be treated as universal QEMU behavior?**
  - Prior project notes report zero clock registers and problematic continue with -S Sources: research/inputs/gdb/second-steps/knowledge-base/itmo-clab-contract.md.
  - QEMU documents stopped startup and partial RCC reset/enable support Sources: hpr-runtime-16, hpr-runtime-17, hpr-runtime-18.
  - Scope: Scoped differently; version-specific hardware model and runner-state behavior must be reproduced

Consensus claims: none asserted; normative obligations and implementation contracts are not an independent empirical consensus. Quotes above are included only where the original extracted claim actually supplied quoted_support.
