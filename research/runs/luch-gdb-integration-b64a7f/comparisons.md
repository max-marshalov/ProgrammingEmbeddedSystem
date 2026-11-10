# Cross-locus comparisons

## 1. Стабильный slot ещё не даёт достоверной переменной

- Compiler locus выбирает O0 slots и version-pinned records, но требует независимых source binding/scope assertions.
- ARM locus требует фактической CFI, способной восстановить caller и его locations.
- Session locus требует актуального остановленного frame выбранной execution generation.
- Синтез: location может быть корректным в ELF и всё равно читаться из неверного кадра или за пределами scope. Итог должен проверять declaration identity, frame/PC и значение вместе, а не только существование slot.
- Калибровка: механизм высоко подтверждён; язык initializer и реальный ARM GDB остаются незакрытыми gates. Нужны semantic test и D11–D15.

## 2. Минимальная отладка и минимальный runtime совместимы

- ARM locus выбирает AADWARF32 .debug_frame вместо автоматического runtime EHABI.
- Compiler locus показывает, что line mode и full должны определяться фактическим emission, а не флагом.
- Синтез: debugger CFI можно генерировать и для line mode; наличие CFI не требует locals и не оправдывает personality dependency. Короткий control на Clang22 подтверждает такую разделимость, но final LLVM23 link не выполнен.
- В итоговом тексте отделить нормативную обязанность, backend recipe и наблюдение control. Уверенность высокая в архитектуре, средняя в переносимости конкретных флагов.

## 3. Правильный DWARF не исправляет чужой образ или неверный startup

- ARM locus связывает final ELF/BIN с VMA/LMA, Thumb conventions и linker retention.
- Session locus требует readback readonly ranges и профильных SP/PC/VTOR до доверия source stop.
- Синтез: host hashes и правильные source paths не доказывают firmware identity; generic loader PC не равен Cortex-M reset. Не проверять mutable RAM как initial image и не сбрасывать RAM target универсальным flash sequence.
- Итог должен предписывать отдельные подтверждённые launch/attach/profile flows и статус unverifiable. Механизмы подтверждены, конкретные target sequences ещё NOT TESTED.

## 4. Граница исследования проходит через наблюдаемые capabilities

- Compiler locus отвергает PASS по current docs, C99 tag и принятому flag name.
- ARM locus не переносит Clang22 ET_REL observation на final ELF/Luch/LLVM23.
- Session locus отвергает PASS по ^done, фиксированному sleep или stale stop event.
- Синтез: доказательства должны последовательно подтверждать release publication, installed binary, parser/target capability, linked artifact и actual execution. Локальный native GDB с ошибкой ARM и итоговым exit0 — реальный контрпример слабой приёмке.
- Уверенность высокая; ни дополнительная ширина поиска, ни семантический вывод модели не заменяют compiler/probe access. Итог фиксирует G0, reference controls и D-ID execution статусы отдельно.

Interim anchors: `interim-compiler-scope-capabilities`, `interim-arm-unwind-artifacts`, `interim-session-startup-identity`. Все три прочитаны, включая завершающие Committed position. После corpus critic этот документ дополняется только новыми ограничениями/опровержениями.

## После проверки корпуса, 2026-11-10

Точные LLVM23.1 source/API и Arm ABI2025Q4 укрепляют документальную часть compiler/ARM позиций, но не переносят Clang22 control на новый backend. Проверка F407 boot/remap и GDB qCRC сужает session-позицию: доверие зависит от конкретного startup и уровня сравнения памяти, а не универсального reset или обещания «всегда побайтового» compare-sections. Достоверность архитектурного разделения высокая; реализация выбранных профилей остаётся непроверенной. Initializer binding и реальная приёмка намеренно остаются открытыми. Подробности попыток и границ: [corpus-critic-results](temp/corpus-critic-results.md).
