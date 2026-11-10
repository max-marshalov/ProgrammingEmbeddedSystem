---
title: "Interim: ARM debugger unwind и доказательство артефактов"
id: "interim-arm-unwind-artifacts"
tags: ["luch-gdb-integration-b64a7f", "locus-arm-unwind-artifacts"]
created: "2026-10-29T00:00:00Z"
type: "interim"
status: "review"
---

# ARM debugger unwind и доказательство артефактов

## Вопрос и позиция

R-DEBUG-1 должен строить минимальную отладочную поддержку через штатную host DWARF CFI без автоматического включения runtime exception unwinding. Это защищает проект от двух ложных решений: принять наличие .ARM.exidx за работающий стек либо включить -funwind-tables для любого GDB-сеанса и затем добавлять отсутствующую personality library. Для начальной P0/P1 цель — .debug_frame, действительные locations и раздельная проверка final ELF/target.

## Разные уровни доказательства

[AADWARF32](https://github.com/ARM-software/abi-aa/blob/main/aadwarf32/aadwarf32.rst) требует .debug_frame для debugger unwind и определяет CFA относительно call site предыдущего кадра. [EHABI32](https://github.com/ARM-software/abi-aa/blob/main/ehabi32/ehabi32.rst) описывает другую задачу runtime раскрутки, включая CANTUNWIND и зависимости от personality. Эти стандарты задают направление, но не подтверждают выбранные flags установленного compiler.

В [current ARMException](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp) debug CFI и EHABI принимаются разными решениями. [ARMFrameLowering](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp) строит frame rules после фактического пролога. Это сильное основание сохранять ownership CFI в backend, но точный LLVM23.1 source path не удалось прочитать через web cache; нельзя объявлять все его параметры доказанными по main.

Локальный [Clang22 C-контроль](../experiments/gdb/clang-arm-result.json) подтверждает более узкое утверждение: -g -gdwarf-4 с -fno-unwind-tables -fno-asynchronous-unwind-tables оставляет .debug_frame с тремя FDE и не добавляет undefined runtime symbols; -funwind-tables в другом варианте добавляет __aeabi_unwind_cpp_pr0. Это объектные файлы для ARM, не Luch и не final ELF. [Установленный GDB17.2](../experiments/gdb/tool-capabilities-result.json) не принимает architecture arm, поэтому динамический bt/caller-locals здесь не проверен.

## Артефакты и отсекаемые выводы

По [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html) raw binary теряет symbols/relocations. По [GNU LMA](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html) адрес загрузки и адрес исполнения могут отличаться. Следствие для проекта: manifest хранит ELF/BIN pair, профиль, адресные диапазоны и происхождение; host SHA не доказывает загруженные байты. Нужен readback неизменяемого code/readonly диапазона с корректным учётом программных точек.

[LLD section rules](https://lld.llvm.org/ELF/linker_script.html) различают NOLOAD/SHT_NOBITS и non-allocatable секции. В контроле .debug_* имеют SHF_ALLOC=0, но отсутствие данных в PT_LOAD проверяется только после линковки. Предпочтение .debug_frame не оправдывает изменения рабочего startup, ABI, RAM reset или заполнение personality stubs.

При повторном чтении main AAELF32 найдена issue date после даты исследования; нормативный Thumb symbol rule закреплён на [2025Q4](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst). Это correction provenance, не независимый новый голос.

## Следующая проверка

Получить принятый LLVM23.1 и ARM GDB, повторить контроль на exact toolchain, связать final ELF с реальным linker script и startup. Сопоставить FDE ranges/CFI с disassembly, проверить unresolved symbols и сегменты, затем выполнить обычную цепочку из трёх вызовов, рекурсию, ранние возвраты и caller locals. Рецепт и ожидаемые ограничения описаны в [досье](../gdb-integration/03-arm-unwind-and-artifacts.md). До этих шагов D07/D12/D17/D18 не получают полный PASS.

## Committed position

Выбираю host .debug_frame через штатный LLVM backend и отдельную проверку ELF/BIN/target identity; runtime EHABI tables включаются только при собственной необходимости рантайма. Уверенность высокая в архитектурном разделении и наблюдении Clang22, средняя в переносимости рецепта на ещё не проверенный LLVM23.1. Позицию изменит воспроизводимый final-ELF/GDB тест на принятом toolchain, доказывающий, что другой поддержанный CFI механизм нужен для обычных кадров или что backend не может сохранить host CFI без обоснованной runtime-зависимости. Наличие секций, нулевой exit code или случайно красивый bt без caller-value assertions позицию не опровергают.
