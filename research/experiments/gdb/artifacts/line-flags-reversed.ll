; ModuleID = 'C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c'
source_filename = "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb\\control.c"
target datalayout = "e-m:e-p:32:32-Fi8-i64:64-v128:64:128-a:0:32-n32-S64"
target triple = "thumbv7em-unknown-none-eabi"

@RESULT = dso_local global i32 0, align 4, !dbg !0
@FLAG = dso_local global i8 0, align 1, !dbg !5

; Function Attrs: noinline nounwind optnone
define dso_local i32 @increment(i32 noundef %0) #0 !dbg !16 {
  %2 = alloca i32, align 4
  %3 = alloca i32, align 4
  store i32 %0, ptr %2, align 4
    #dbg_declare(ptr %2, !20, !DIExpression(), !21)
    #dbg_declare(ptr %3, !22, !DIExpression(), !23)
  %4 = load i32, ptr %2, align 4, !dbg !24
  %5 = add nsw i32 %4, 1, !dbg !25
  store i32 %5, ptr %3, align 4, !dbg !23
  %6 = load i32, ptr %3, align 4, !dbg !26
  ret i32 %6, !dbg !27
}

; Function Attrs: noinline nounwind optnone
define dso_local i32 @worker(i32 noundef %0) #0 !dbg !28 {
  %2 = alloca i32, align 4
  %3 = alloca i32, align 4
  %4 = alloca i32, align 4
  store i32 %0, ptr %2, align 4
    #dbg_declare(ptr %2, !29, !DIExpression(), !30)
    #dbg_declare(ptr %3, !31, !DIExpression(), !32)
  %5 = load i32, ptr %2, align 4, !dbg !33
  %6 = call i32 @increment(i32 noundef %5) #1, !dbg !34
  store i32 %6, ptr %3, align 4, !dbg !32
    #dbg_declare(ptr %4, !35, !DIExpression(), !36)
  %7 = load i32, ptr %3, align 4, !dbg !37
  %8 = add nsw i32 %7, 5, !dbg !38
  store i32 %8, ptr %4, align 4, !dbg !36
  %9 = load i32, ptr %4, align 4, !dbg !39
  ret i32 %9, !dbg !40
}

; Function Attrs: noinline nounwind optnone
define dso_local void @entry() #0 !dbg !41 {
  %1 = alloca i32, align 4
  %2 = alloca i32, align 4
    #dbg_declare(ptr %1, !44, !DIExpression(), !45)
  store i32 10, ptr %1, align 4, !dbg !45
    #dbg_declare(ptr %2, !46, !DIExpression(), !47)
  %3 = load i32, ptr %1, align 4, !dbg !48
  %4 = call i32 @worker(i32 noundef %3) #1, !dbg !49
  store i32 %4, ptr %2, align 4, !dbg !47
  %5 = load i32, ptr %2, align 4, !dbg !50
  store volatile i32 %5, ptr @RESULT, align 4, !dbg !51
  %6 = load i32, ptr %2, align 4, !dbg !52
  %7 = icmp eq i32 %6, 16, !dbg !53
  %8 = zext i1 %7 to i8, !dbg !54
  store i8 %8, ptr @FLAG, align 1, !dbg !54
  ret void, !dbg !55
}

attributes #0 = { noinline nounwind optnone "no-builtins" "no-trapping-math"="true" "stack-protector-buffer-size"="8" "target-cpu"="cortex-m4" "target-features"="+armv7e-m,+dsp,+fp16,+hwdiv,+thumb-mode,+vfp2sp,+vfp3d16sp,+vfp4d16sp,-aes,-bf16,-cdecp0,-cdecp1,-cdecp2,-cdecp3,-cdecp4,-cdecp5,-cdecp6,-cdecp7,-crc,-crypto,-d32,-dotprod,-fp-armv8,-fp-armv8d16,-fp-armv8d16sp,-fp-armv8sp,-fp16fml,-fp64,-fullfp16,-hwdiv-arm,-i8mm,-lob,-mve,-mve.fp,-neon,-pacbti,-ras,-sb,-sha2,-vfp2,-vfp3,-vfp3d16,-vfp3sp,-vfp4,-vfp4d16,-vfp4sp" }
attributes #1 = { nobuiltin "no-builtins" }

!llvm.dbg.cu = !{!2}
!llvm.module.flags = !{!11, !12, !13, !14}
!llvm.ident = !{!15}

!0 = !DIGlobalVariableExpression(var: !1, expr: !DIExpression())
!1 = distinct !DIGlobalVariable(name: "RESULT", scope: !2, file: !7, line: 2, type: !9, isLocal: false, isDefinition: true)
!2 = distinct !DICompileUnit(language: DW_LANG_C11, file: !3, producer: "clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)", isOptimized: false, runtimeVersion: 0, emissionKind: FullDebug, globals: !4, splitDebugInlining: false, nameTableKind: None)
!3 = !DIFile(filename: "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb/control.c", directory: "C:/Users/User/Documents/Projects/ProgrammingEmbeddedSystem/ProgrammingEmbeddedSystem")
!4 = !{!0, !5}
!5 = !DIGlobalVariableExpression(var: !6, expr: !DIExpression())
!6 = distinct !DIGlobalVariable(name: "FLAG", scope: !2, file: !7, line: 3, type: !8, isLocal: false, isDefinition: true)
!7 = !DIFile(filename: "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb\\control.c", directory: "")
!8 = !DIBasicType(name: "_Bool", size: 8, encoding: DW_ATE_boolean)
!9 = !DIDerivedType(tag: DW_TAG_volatile_type, baseType: !10)
!10 = !DIBasicType(name: "int", size: 32, encoding: DW_ATE_signed)
!11 = !{i32 7, !"Dwarf Version", i32 4}
!12 = !{i32 2, !"Debug Info Version", i32 3}
!13 = !{i32 1, !"wchar_size", i32 4}
!14 = !{i32 1, !"min_enum_size", i32 4}
!15 = !{!"clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)"}
!16 = distinct !DISubprogram(name: "increment", scope: !7, file: !7, line: 5, type: !17, scopeLine: 5, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !2, retainedNodes: !19)
!17 = !DISubroutineType(types: !18)
!18 = !{!10, !10}
!19 = !{}
!20 = !DILocalVariable(name: "x", arg: 1, scope: !16, file: !7, line: 5, type: !10)
!21 = !DILocation(line: 5, column: 45, scope: !16)
!22 = !DILocalVariable(name: "bumped", scope: !16, file: !7, line: 6, type: !10)
!23 = !DILocation(line: 6, column: 9, scope: !16)
!24 = !DILocation(line: 6, column: 18, scope: !16)
!25 = !DILocation(line: 6, column: 20, scope: !16)
!26 = !DILocation(line: 7, column: 12, scope: !16)
!27 = !DILocation(line: 7, column: 5, scope: !16)
!28 = distinct !DISubprogram(name: "worker", scope: !7, file: !7, line: 10, type: !17, scopeLine: 10, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !2, retainedNodes: !19)
!29 = !DILocalVariable(name: "x", arg: 1, scope: !28, file: !7, line: 10, type: !10)
!30 = !DILocation(line: 10, column: 42, scope: !28)
!31 = !DILocalVariable(name: "bumped", scope: !28, file: !7, line: 11, type: !10)
!32 = !DILocation(line: 11, column: 9, scope: !28)
!33 = !DILocation(line: 11, column: 28, scope: !28)
!34 = !DILocation(line: 11, column: 18, scope: !28)
!35 = !DILocalVariable(name: "total", scope: !28, file: !7, line: 12, type: !10)
!36 = !DILocation(line: 12, column: 9, scope: !28)
!37 = !DILocation(line: 12, column: 17, scope: !28)
!38 = !DILocation(line: 12, column: 24, scope: !28)
!39 = !DILocation(line: 13, column: 12, scope: !28)
!40 = !DILocation(line: 13, column: 5, scope: !28)
!41 = distinct !DISubprogram(name: "entry", scope: !7, file: !7, line: 16, type: !42, scopeLine: 16, flags: DIFlagPrototyped, spFlags: DISPFlagDefinition, unit: !2, retainedNodes: !19)
!42 = !DISubroutineType(types: !43)
!43 = !{null}
!44 = !DILocalVariable(name: "input", scope: !41, file: !7, line: 17, type: !10)
!45 = !DILocation(line: 17, column: 9, scope: !41)
!46 = !DILocalVariable(name: "output", scope: !41, file: !7, line: 18, type: !10)
!47 = !DILocation(line: 18, column: 9, scope: !41)
!48 = !DILocation(line: 18, column: 25, scope: !41)
!49 = !DILocation(line: 18, column: 18, scope: !41)
!50 = !DILocation(line: 19, column: 14, scope: !41)
!51 = !DILocation(line: 19, column: 12, scope: !41)
!52 = !DILocation(line: 20, column: 12, scope: !41)
!53 = !DILocation(line: 20, column: 19, scope: !41)
!54 = !DILocation(line: 20, column: 10, scope: !41)
!55 = !DILocation(line: 21, column: 1, scope: !41)
