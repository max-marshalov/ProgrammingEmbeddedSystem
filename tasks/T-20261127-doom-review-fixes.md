# T-20261127-doom-review-fixes — устранение review findings Doom/QEMU perf

- **Status:** done
- **Spec:** R-DOOM-1
- **Parent:** T-20261127-doom-qemu-perf
- **Blocked by:** —
- **Model:** opencode-go/hungerg-free

## Goal

Устранить review findings ветки `feature/doom-port...perf/doom-qemu-perf` без
изменения отрендеренного изображения, игрового состояния и QEMU-метрик.
Исправления выполняются атомарными коммитами.

## Findings

### Blocking

- `TASKS.md`: две завершённые задачи всё ещё помечены как «Реализация не начата».
- `research/doom-qemu-perf-2026-11-27.md`: rejected-раздел запрещает coalescing,
  который уже принят через `plot_page`.

### Correctness and robustness

- `qemu_perf.py`: повторно используемый `tcg.json` может быть принят за новый.
- Render tape содержит 5 слов вместо установленных 9.
- Нет внешнего timeout у QEMU-запуска профилировщика.
- `checked()` не оборачивал `TimeoutExpired`, а тест не пропускал отсутствие
  dev-пакета `glib-2.0` при наличии самого `pkg-config`.
- Нет проверок длины dump и полей TCG-отчёта.
- Render/stream делают частично бесполезные dumps.
- `GMutex` плагина не инициализирован статически.
- `probe_stream` дублирует `TAPE_BASE` вместо `tape_u32(0)`.

### Regression coverage

- Нет автоматического exact-frame gate для batched flat/sky path.
- Нет теста stream frame-limit tape и stream-пути профилировщика.
- `test_qemu_perf.py` не пропускает окружение без внешних зависимостей и не
  проверяет stream/report/schema/symbol behavior.

### Documentation and evidence

- Baseline hotspot `28.32M` не воспроизводится: сумма всех блоков `28,778,991`.
- Gitignored build artifacts названы источниками задачи.
- Combined-image hashes/padding не зафиксированы в task/memory записях.
- Команды воспроизводимости расходятся; нет cwd и `stream --frames 256`.
- Status/spec/research неполно или неоднозначно описывают hoisting, `plot` scope,
  intermediate/current firmware sizes и exact-output gates.
- Plan-session memory содержит устаревшую цель «without starting implementation».

## Plan

1. [x] Зафиксировать задачу и review findings; проверить текущее состояние.
2. [x] Исправить profiler/tape contracts, validation, timeouts и plugin init.
3. [x] Расширить `test_qemu_perf.py`: prerequisites, render/stream, stale report,
   schema/symbols и frame-limit behavior.
4. [x] Добавить exact SHA-256 для четырёх render-кадров в `test_render.py`.
5. [x] Исправить research/README/status/spec/task/memory evidence и команды.
6. [x] Запустить focused exact, profiler, stream, size и flash gates.
7. [x] Сделать атомарные коммиты, закрыть задачу и обновить локальные views.

## Acceptance

- Все review findings закрыты или явно отмечены как осознанный non-issue.
- Четыре render-кадра проверяются по точным SHA-256.
- Stream workload проверяет tape limit, diagnostics, repeatability и growth.
- Profiler не принимает старый отчёт, валидирует schema/поля и имеет timeout.
- Render tape соответствует 9-word contract; platform tape base не дублируется.
- Документация воспроизводима из указанного cwd и не противоречит реализации.
- Task statuses, combined hashes/padding и baseline hotspot согласованы.
- Focused gates зелёные; firmware/combined image остаются в бюджете.
- Каждый логический блок исправлений имеет отдельный Conventional Commit.

## Non-goals

- Изменение рендера, игровой логики, fixed timestep или WAD assets.
- Новые оптимизации производительности и пересчёт baseline/after метрик.
- Board/FPS claims без доступа к плате.
- Переписывание истории уже опубликованных коммитов.

## Result

Завершено 2026-11-27. Task commit `f5d554b4`; profiler/tape/test commit
`9a1108166`. Профилировщик валидирует свежий report, schema/counters/dump layouts,
имеет внешний timeout и явно инициализирует mutex. Render/stream tape contracts
синхронизированы; четыре кадра закреплены SHA-256, короткий stream workload
проверяет limit, diagnostics, repeatability и growth. Research/README/spec/tasks/
memory согласованы, combined padding/hash и точный hotspot зафиксированы.
Focused exact/profiler/stream/walkthrough/size/flash gates зелёные; повторные
render/16/256 TCG reports совпадают с accepted flat-span counters и кадрами.
Follow-up review P3: `checked()` нормализует `TimeoutExpired` в `RuntimeError`;
self-test пропускается при отсутствии GLib dev даже при наличии `pkg-config`.
