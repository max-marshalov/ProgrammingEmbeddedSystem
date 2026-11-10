; ModuleID = 'C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c'
source_filename = "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb\\control.c"
target datalayout = "e-m:e-p:32:32-Fi8-i64:64-v128:64:128-a:0:32-n32-S64"
target triple = "thumbv7em-unknown-none-eabi"

@RESULT = dso_local global i32 0, align 4
@FLAG = dso_local global i8 0, align 1

; Function Attrs: noinline nounwind optnone
define dso_local i32 @increment(i32 noundef %0) #0 !dbg !7 {
  %2 = alloca i32, align 4
  %3 = alloca i32, align 4
  store i32 %0, ptr %2, align 4
  %4 = load i32, ptr %2, align 4, !dbg !11
  %5 = add nsw i32 %4, 1, !dbg !12
  store i32 %5, ptr %3, align 4, !dbg !13
  %6 = load i32, ptr %3, align 4, !dbg !14
  ret i32 %6, !dbg !15
}

; Function Attrs: noinline nounwind optnone
define dso_local i32 @worker(i32 noundef %0) #0 !dbg !16 {
  %2 = alloca i32, align 4
  %3 = alloca i32, align 4
  %4 = alloca i32, align 4
  store i32 %0, ptr %2, align 4
  %5 = load i32, ptr %2, align 4, !dbg !17
  %6 = call i32 @increment(i32 noundef %5) #1, !dbg !18
  store i32 %6, ptr %3, align 4, !dbg !19
  %7 = load i32, ptr %3, align 4, !dbg !20
  %8 = add nsw i32 %7, 5, !dbg !21
  store i32 %8, ptr %4, align 4, !dbg !22
  %9 = load i32, ptr %4, align 4, !dbg !23
  ret i32 %9, !dbg !24
}

; Function Attrs: noinline nounwind optnone
define dso_local void @entry() #0 !dbg !25 {
  %1 = alloca i32, align 4
  %2 = alloca i32, align 4
  store i32 10, ptr %1, align 4, !dbg !26
  %3 = load i32, ptr %1, align 4, !dbg !27
  %4 = call i32 @worker(i32 noundef %3) #1, !dbg !28
  store i32 %4, ptr %2, align 4, !dbg !29
  %5 = load i32, ptr %2, align 4, !dbg !30
  store volatile i32 %5, ptr @RESULT, align 4, !dbg !31
  %6 = load i32, ptr %2, align 4, !dbg !32
  %7 = icmp eq i32 %6, 16, !dbg !33
  %8 = zext i1 %7 to i8, !dbg !34
  store i8 %8, ptr @FLAG, align 1, !dbg !34
  ret void, !dbg !35
}

attributes #0 = { noinline nounwind optnone "no-builtins" "no-trapping-math"="true" "stack-protector-buffer-size"="8" "target-cpu"="cortex-m4" "target-features"="+armv7e-m,+dsp,+fp16,+hwdiv,+thumb-mode,+vfp2sp,+vfp3d16sp,+vfp4d16sp,-aes,-bf16,-cdecp0,-cdecp1,-cdecp2,-cdecp3,-cdecp4,-cdecp5,-cdecp6,-cdecp7,-crc,-crypto,-d32,-dotprod,-fp-armv8,-fp-armv8d16,-fp-armv8d16sp,-fp-armv8sp,-fp16fml,-fp64,-fullfp16,-hwdiv-arm,-i8mm,-lob,-mve,-mve.fp,-neon,-pacbti,-ras,-sb,-sha2,-vfp2,-vfp3,-vfp3d16,-vfp3sp,-vfp4,-vfp4d16,-vfp4sp" }
attributes #1 = { nobuiltin "no-builtins" }

!llvm.dbg.cu = !{!0}
!llvm.module.flags = !{!2, !3, !4, !5}
!llvm.ident = !{!6}

!0 = distinct !DICompileUnit(language: DW_LANG_C11, file: !1, producer: "clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)", isOptimized: false, runtimeVersion: 0, emissionKind: LineTablesOnly, splitDebugInlining: false, nameTableKind: None)
!1 = !DIFile(filename: "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb/control.c", directory: "C:/Users/User/Documents/Projects/ProgrammingEmbeddedSystem/ProgrammingEmbeddedSystem")
!2 = !{i32 7, !"Dwarf Version", i32 4}
!3 = !{i32 2, !"Debug Info Version", i32 3}
!4 = !{i32 1, !"wchar_size", i32 4}
!5 = !{i32 1, !"min_enum_size", i32 4}
!6 = !{!"clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)"}
!7 = distinct !DISubprogram(name: "increment", scope: !8, file: !8, line: 5, type: !9, scopeLine: 5, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !0)
!8 = !DIFile(filename: "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb\\control.c", directory: "")
!9 = !DISubroutineType(types: !10)
!10 = !{}
!11 = !DILocation(line: 6, column: 18, scope: !7)
!12 = !DILocation(line: 6, column: 20, scope: !7)
!13 = !DILocation(line: 6, column: 9, scope: !7)
!14 = !DILocation(line: 7, column: 12, scope: !7)
!15 = !DILocation(line: 7, column: 5, scope: !7)
!16 = distinct !DISubprogram(name: "worker", scope: !8, file: !8, line: 10, type: !9, scopeLine: 10, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !0)
!17 = !DILocation(line: 11, column: 28, scope: !16)
!18 = !DILocation(line: 11, column: 18, scope: !16)
!19 = !DILocation(line: 11, column: 9, scope: !16)
!20 = !DILocation(line: 12, column: 17, scope: !16)
!21 = !DILocation(line: 12, column: 24, scope: !16)
!22 = !DILocation(line: 12, column: 9, scope: !16)
!23 = !DILocation(line: 13, column: 12, scope: !16)
!24 = !DILocation(line: 13, column: 5, scope: !16)
!25 = distinct !DISubprogram(name: "entry", scope: !8, file: !8, line: 16, type: !9, scopeLine: 16, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !0)
!26 = !DILocation(line: 17, column: 9, scope: !25)
!27 = !DILocation(line: 18, column: 25, scope: !25)
!28 = !DILocation(line: 18, column: 18, scope: !25)
!29 = !DILocation(line: 18, column: 9, scope: !25)
!30 = !DILocation(line: 19, column: 14, scope: !25)
!31 = !DILocation(line: 19, column: 12, scope: !25)
!32 = !DILocation(line: 20, column: 12, scope: !25)
!33 = !DILocation(line: 20, column: 19, scope: !25)
!34 = !DILocation(line: 20, column: 10, scope: !25)
!35 = !DILocation(line: 21, column: 1, scope: !25)
