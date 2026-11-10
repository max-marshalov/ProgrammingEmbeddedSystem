# Исследования для R-DEBUG-1

Поддерживающий пакет к [спецификации интеграции GDB](../../specs/2026-10-29-gdb-integration.md). Исследование начато 2026-10-29, завершено 2026-11-10. Документированные механизмы, решения проекта, локальные контрольные опыты и непроверенные условия реализации отмечены отдельно.

## Досье

| Материал | Основные вопросы | R-DEBUG-1 / приёмка |
|---|---|---|
| [01. Координаты и LLVM](01-source-and-llvm.md) | UTF-8/ANTLR/Kotlin, paths, IR origins, records, emitter/API и effective debug mode | Разделы 3–8; D02/D10/D18/D19 |
| [02. Переменные и scopes](02-variables-and-scopes.md) | Scalar types, bool storage, parameters/static, shadowing, initializer ambiguity, C-keyword names | Раздел 8; D11–D15 |
| [03. ARM unwind и артефакты](03-arm-unwind-and-artifacts.md) | .debug_frame, EHABI, CFA/SP/LR, ELF/BIN, VMA/LMA, Thumb и linker retention | Разделы 7/9/10; D01/D07/D12/D17/D18 |
| [04. Launch, attach и targets](04-launch-attach-and-targets.md) | F407/QEMU/cLab, reset/MSP/PC/VTOR, probe/server hooks и target identity | Раздел 10; D01–D03/D16–D19 |
| [05. Состояние GDB и runner](05-gdb-state-and-runner.md) | Tokenless async events, execution generation, stop/frame validity, deadlines и process ownership | Разделы 11/13; D03–D06/D11/D12/D19/D20 |
| [06. Совместимость и приёмка](06-toolchain-and-acceptance.md) | Published/installed/compatible, наблюдаемые postconditions и уровни доказательства | G0, разделы 3/12/13/15; D01–D20 |

Все источники: [реестр](source-registry.md); первичные URL и методы чтения находятся в карточках. [Общий исследовательский вывод](../notes/final_report_luch-gdb-integration-b64a7f.md) объединяет решения и противоречия, не заменяя подробные досье.

## Выполненные контрольные проверки

[Скрипты, команды, наблюдения и JSON](../experiments/gdb/README.md): reference model координат, PATH/capability audit и C/Clang22 ARM object controls с readelf. Проверены различия code-point/UTF-16/byte offsets, фактический line/full emission при разном порядке флагов, host CFI без runtime personality dependency, влияние -funwind-tables и ограничения установленного native GDB.

Ни один D-ID будущей интеграции не получил PASS за эти подготовительные опыты. Не выполнялись сборка «луча», final firmware ELF, QEMU session или STM32/OpenOCD session. Отсутствующий compiler, ARM GDB и доступ к плате остаются G0/аппаратными условиями.

## Как собран и проверен пакет

Применён закреплённый Hyperresearch v0.9.0 из `agents-workflow/vendor/hyperresearch` (commit d3011f2), полноценный persistent vault и full-процесс: декомпозиция, многопозиционный сбор, карта противоречий, независимые loci analysts, три depth-позиции, сверка, три черновика и итоговый аудит. Манифест запуска: [run.json](../runs/luch-gdb-integration-b64a7f/run.json); он является фактическим статусом выполнения, а не обещанием прохождения ещё не завершённых стадий.

Все стадии завершены; [финальная проверка `run finish`](../runs/luch-gdb-integration-b64a7f/ship-gate.json) — passed, статус `done`. Корпус: 85 первичных страниц/файлов; итоговый отчёт — 3197 слов. Четыре рецензента дали 5 замечаний, все исправлены; отдельная проверка 57 привязок цитат дала 6 точечных исправлений, включая 5 со статусом critical, все закрыты.

[Проверка готового пакета](../runs/luch-gdb-integration-b64a7f/final-validation.json): 100 Markdown-файлов, исходные хеши, сохранённый PDF и JSON проверены; ошибок нет. Ветка остаётся `specs/gdb-integration`, человеческие документы не изменены.

Аудит доступен для проверки: [рецензии по возражениям](../runs/luch-gdb-integration-b64a7f/critic-findings-dialectic.json), [глубине](../runs/luch-gdb-integration-b64a7f/critic-findings-depth.json), [полноте](../runs/luch-gdb-integration-b64a7f/critic-findings-width.json), [соответствию запросу](../runs/luch-gdb-integration-b64a7f/critic-findings-instruction.json); [первый журнал правок](../runs/luch-gdb-integration-b64a7f/patch-log.json), [проверка цитат](../runs/luch-gdb-integration-b64a7f/cite-check-findings.json), [исправления цитат](../runs/luch-gdb-integration-b64a7f/cite-check-patch-log.json), [вычитка](../runs/luch-gdb-integration-b64a7f/polish-log.json), [решения по читаемости](../runs/luch-gdb-integration-b64a7f/readability-decisions.json).

Процедуры Claude Code исполнены через чтение rendered skills и Codex subagents; отсутствующий native Skill tool и ограничения параллельности отражены в [scaffold](../runs/luch-gdb-integration-b64a7f/scaffold.md). Исполняется именно пакет репозитория через `python research/tools/hpr.py`, а не глобальная editable-установка из другого проекта. Root CLAUDE.md после bootstrap оставлен исходным; глобальные настройки и зависимости не менялись.

Внешние чтения зарегистрированы в URL-to-note таблице через [адаптер](../tools/register_gdb_sources.py) с исходными методом/днём и без выдуманного full-content hash; [протокол импорта](../runs/luch-gdb-integration-b64a7f/temp/external-source-registration.json). Это устранило 57 первоначально неразрешённых CLI-ссылок. Точная [редакция RM0090 Rev17](../inputs/gdb/source-evidence/RM0090-Rev17.pdf) сохранена отдельно от LFS-кэша с [SHA-256](../inputs/gdb/source-evidence/manifest.json).

Карточки содержат краткие собственные резюме и короткие проверяемые выдержки. Разные страницы одного upstream — ширина технического покрытия, не независимый научный консенсус. Недоступные варианты источников и неизмеримые здесь вопросы сохраняются в реестре/логе, не превращаются в подтверждённые факты.

## Исходный контекст

- [Предыдущий отчёт GDB/STM32](../notes/gdb-stm32-luch-2026-10-29.md).
- [Разбор входной спецификации](../notes/gdb-integration-review-2026-10-29.md).
- [Оригинальная спецификация и снимки second-steps с SHA-256](../inputs/gdb/README.md).

Документы `docs/` остаются человеческими источниками. Уточнения по initializer binding и требованию DWARF в сыром BIN записаны в draft R-DEBUG-1 и исследованиях; исходные документы не переписывались.
