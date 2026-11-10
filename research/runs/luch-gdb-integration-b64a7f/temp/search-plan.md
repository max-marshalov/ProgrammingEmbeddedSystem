# Width search plan

All search results are candidates; source cards count only actually opened primary pages. Same-project pages add technical coverage, not independent organizational consensus. Minimum 45 source notes, target 55–80. Three child workers are used due to host concurrency, with follow-up waves for gaps.

| Atomic item | Breadth searches | Canonical/depth searches | Adversarial searches | Owner |
|---|---|---|---|---|
| Q1 toolchain readiness | LLVM release versions; GDB release versions; Kotlin releases | release archives; source tags; local binary capabilities | unavailable future versions; native GDB lacks ARM; vendor flags differ | root/B |
| Q2 spans/paths | ANTLR token indices; Kotlin strings; GDB source paths | CodePointCharStream API; DWARF line table standard; Kotlin Unicode docs | code points vs UTF16 vs bytes; CRLF; non-BMP; duplicate basename | root |
| Q3 metadata | LLVM debug records; DICompileUnit; module flags | LangRef specialized metadata; DIBuilder; upstream verifier tests | LineTablesOnly lacks function DIEs; old intrinsics; LLVM version drift | A |
| Q4 values/scope | LLVM local/global debug variables; DWARF locations | DWARF4 lexical scopes and location expressions; debug assignment tracking | shadowing same block; stale register; bool i1 vs memory byte; optimized out | A |
| Q5 unwind | ARM DWARF CFI; EHABI; GDB ARM unwind | Arm ABI EHABI/AAPCS; LLVM ARM backend source; .debug_frame | uwtable adds runtime dependencies; .ARM.exidx CANTUNWIND; frame pointer not enough | B |
| Q6 artifacts | llvm objcopy binary; lld script sections; readelf | ELF ABI program headers; Thumb symbols; GDB compare-sections | NOLOAD grows BIN; wrong LMA/VMA; hash host not target; software breakpoint modifies code | B |
| Q7 targets | OpenOCD GDB; QEMU STM32; STM32F407 debug | OpenOCD target events; QEMU generic loader; ST debug manual | reset loses RAM vectors; -S continue issue; SWD adapter differs; cLab no GDB endpoint | C |
| Q8 orchestration | GDB MI syntax; Python events; execution commands | MI result/async grammar; GDB manual commands; subprocess API | ^done is not stop; stale frame; attach reset hook; CLI regex failures | C |
| Q9 acceptance | llvm-dwarfdump verify; GDB Python tests; source stepping | LLVM debugify/dexter; GDB testsuite scope tests | artifact presence vs execution; test asserts wrong shadow; timeout cleans other process | all |

## Planned explicit queries

1. site:llvm.org/docs SourceLevelDebugging debug records
2. site:llvm.org/docs LangRef DICompileUnit DISubprogram DILocalVariable
3. site:llvm.org/docs RemoveDIs debug records migration
4. site:llvm.org/docs DebugInfoAssignmentTracking
5. site:llvm.org/docs HowToUpdateDebugInfo
6. site:llvm.org/docs CommandGuide llvm-dwarfdump verify
7. site:llvm.org/docs DebuggingJITedCode DWARF
8. site:llvm.org docs LineTablesOnly limitations
9. site:llvm.org debug info optimized out stack variables
10. site:sourceware.org/gdb unsupported languages minimal
11. site:dwarfstd.org DWARF4 lexical block variable scope locations
12. site:llvm.org tutorial LangImpl09 debug variables
13. site:antlr.org CodePointCharStream index code points
14. site:antlr.org Token getStartIndex getStopIndex
15. site:kotlinlang.org docs strings UTF-16 surrogate pairs
16. site:sourceware.org/gdb Source-Path substitute-path
17. site:sourceware.org/gdb Source-and-Machine-Code info line
18. site:github.com/ARM-software/abi-aa aapcs32 ehabi32 aadwarf32 aaelf32
19. site:llvm.org ARMAsmPrinter emitCFISections debug_frame
20. site:llvm.org uwtable ARM CANTUNWIND debug_frame
21. site:sourceware.org/binutils as CFI-directives cfi_sections
22. site:llvm.org ld.lld linker script NOLOAD orphan debug sections
23. site:llvm.org CommandGuide llvm-objcopy binary
24. site:sourceware.org/binutils readelf debug frames
25. site:sourceware.org/gdb compare-sections software breakpoint
26. site:releases.llvm.org download latest releases
27. site:sourceware.org/gdb news release
28. site:openocd.org GDB-and-OpenOCD load reset
29. site:openocd.org CPU-Configuration gdb-attach event
30. site:openocd.org Server-Configuration memory map
31. site:qemu.org system gdb -S single-step
32. site:qemu.org generic loader force-raw CPU-num
33. site:qemu.org stm32 netduinoplus2 limitations
34. site:st.com STM32F407 SWD FPB DWT debug
35. site:sourceware.org/gdb GDB_002fMI-Output-Syntax
36. site:sourceware.org/gdb GDB_002fMI-Result-Records
37. site:sourceware.org/gdb GDB_002fMI-Async-Records
38. site:sourceware.org/gdb Python API events stop breakpoint
39. site:sourceware.org/gdb Frames Selecting-a-Frame
40. site:sourceware.org/gdb Continuing-and-Stepping finish next
41. site:llvm.org docs Debugify
42. site:llvm.org docs DebuggingTools Dexter
43. site:sourceware.org/gdb set breakpoint pending hardware resource
44. site:openocd.org reset halt RAM load limitations
45. site:sourceware.org/gdb auto-load safe-path security

Search output and reads are logged by each worker in its batch report; exact candidate URLs, support and failures go to source manifests. Canonical source chains take priority over academic APIs because this task specifies implementation contracts, not an empirical scientific literature.
