# Task registry

Task files live in `tasks/`. The local index `tasks/INDEX.md` is generated; never edit or
commit it.

## IDs

- New task: `T-YYYYMMDD-<slug>`, file `tasks/T-YYYYMMDD-<slug>.md`.
- `<slug>` is lowercase ASCII kebab-case; the capture date is the ID date.
- Legacy `T-1` … `T-42` are frozen: do not rename or renumber them.
- On collision, append `-2`, `-3`, … to both the slug and the ID.

Run from the repository root:

```sh
python3 agents-workflow/maintenance/scripts/task_index.py
```

The index is local metadata. The task file is the source of truth for status, spec, ADR,
description, DoD, and acceptance criteria.

## Ordering

T-1 still blocks cLab error reporting: without termination from the
fault handler the service reports a load error instead of the program's
failure. The standalone side of the same path is verified in
R-RUNTIME-2, but cLab has its own termination condition.

T-2 is done for the clang reference pipeline; T-8 is its
compiler-emitted-image half and waits for the first compiler image.

T-3 waits for the compiler to produce its first image. T-5 can start
earlier: it promotes the already measured F427 boot path, and the
compiler plugs into it later. T-6 is independent of both and can run in
parallel.

T-4 has the lowest urgency: its items have working estimates today, and
each costs a stand upload. T-9 is done: standalone BKPT escalates with
`HFSR.DEBUGEVT`, not `FORCED`, and `luch_error_code` identifies the
language error; the cLab FORCED claim still needs reconciliation if it
becomes load-bearing. T-10 is done: the physical button is active-low,
bounce-free at EXTI thanks to the board RC filter, and the ISR records
only timestamps/level.

T-7 depends on a language-surface decision (`print`) and stays in the
backlog. T-11 is done: I2C1 scanned cleanly, the OLED reset/init/frame
path works and the user confirmed readable text. T-12 is done: the
LSM9DS1 AG/mag addresses, MCP79411 RTCC/EEPROM addresses, keypad scan
and RTC timekeeping are measured, and a 20-cycle OLED+keypad bus mix
runs without errors. T-13 records the flash-programming limitation:
one program per cold boot works, a second operation can wedge the
controller; the recovery path is measured but not yet automated.
T-15 is done: cross-row keypad triples read without phantom bits, RTC
drift/alarm/SRAM/EEPROM are measured, and the LSM9DS1 X/Y channels are
shown saturated under motion. T-16 stays open for a known-good LSM9DS1
or a replacement, because the accelerometer cannot be used as a
gravity reference as-is.

T-17 is the hardware regression of the rebuilt tree. It is blocked only
by board access: the code builds, but has not run on the SDK-1.1M since
the lost working tree was reconstructed. The procedure is
`experiments/sdk11m-probe/MANUAL_RUN.md`; the optional `09` reflash
still depends on the one-program-per-cold-boot rule from T-13.

T-14 is the compiler-side half of the `@critical` work: the hardware
probes 10-15 in `experiments/sdk11m-probe` verified the PRIMASK
semantics, EXTI/SysTick/UART behaviour and masked-fault escalation, but
not generated code. It stays in the backlog until the first
compiler-emitted image, then checks every exit path, barriers and
effect rules.

## Changelog

- 2026-12-08: review round PR #21 (request changes от sergoops) выполнен:
  CI перенесён в корень `.github/workflows/vscode-luch-ci.yml` (сборка JAR,
  `set -e`, `npm ci`), закрыта гонка устаревших диагностик (счётчик запусков
  на uri), грамматика (`0xFF`/`3.14`/`void`), normPath без понижения регистра
  на posix, экранирование shell-аргументов сборки, асинхронная проверка Java,
  фикстуры тестов в mkdtemp, file-URI через `pathToFileURL`, обещание `\0`
  убрано из R-VSCODE-1 (в языке его нет), task-чекбоксы отмечены. Тесты
  10+8+9+2 зелёные, `.vsix` 0.1.3 собирается. Открыто: rebase/merge на main,
  судьба `prompts/2026-11-25.md` (добавлен базовым коммитом ветки).

- 2026-12-08: создана и выполнена T-20261208-vscode-luch-test-coverage (spec
  R-VSCODE-1): безголовый LSP-тест (fork `--node-ipc`: импорты несохранённого
  документа, severity Error, реальные пути) и структурный тест грамматики;
  сервер переведён на API `vscode-languageserver@^9` (`createServer()` в v9
  отсутствовал — LSP падал при старте). `npm test`: 9 unit + 6 грамматика +
  8 LSP + 2 интеграция. Найдено: workflow CI лежит во `vscode-luch/.github/`
  и GitHub его не запускает — перенос в корень ждёт решения владельца.

- 2026-12-08: создана и выполнена T-20261208-vscode-luch-fixes (spec
  R-VSCODE-1): починен базовый цикл проверки `vscode-luch/` — временный файл
  в каталоге исходника (относительные импорты резолвятся), `severity: Error`
  (1), единый поиск JAR с sibling `../compiler`, диалог прошивки без `.elf`,
  подсветка строковых литералов и `str`. `npm test` зелёный (9 unit + 2
  интеграционных), `.vsix` собирается.

- 2026-11-27: выполнена T-20261127-doom-review-fixes: profiler validation,
  canonical tape/dumps, exact render SHA-256, stream-limit/timeout tests и skip
  без GLib dev; документация и evidence согласованы. Коммиты `f5d554b4`, `9a1108166`.

- 2026-11-27: создана T-20261127-doom-flat-span: байтовый span-рендер
  `fill_column`, один framebuffer RMW на страницу вместо восьми пиксельных;
  exact-output, TCG, full-route и resource gates. Выполнена; отчёт в research.

- 2026-11-27: создана T-20261127-doom-qemu-perf: воспроизводимый TCG-профиль
  Doom, фиксированные render/gameplay workload и оптимизация только измеренных
  hot paths. QEMU-counts не считаются циклами F427; board-приёмка отложена.
  Реализация завершена; exact frames, state и полный rendered route сохранены.

- 2026-11-26: создана T-20261126-doom-fixed-timestep: нормализация скорости
  игры независимо от фактического fps; выполнять после запуска порта на
  SDK-1.1M.

- 2026-11-26: создана T-20261126-doom-weapon-sprite: отображение
  небольшого оружия от первого лица с отдачей и вспышкой; задача в backlog,
  реализация не начата.
- 2026-11-26: выполнена T-20261126-doom-hud-groups: HUD разделён на
  `H`/`A`/`B` (HP/Armor/Bullets), 3×5 цифры, промежутки 5 px, открытая `B`; добавлены
  `probe_hud`/`test_hud.sh`; firmware 84,560 B, data+bss 35,232 B.

- 2026-11-26: создана T-20261126-doom-review-remediation: план
  исправления review `main...feature/doom-port` — R0 review-gate,
  R1 flash clock/I2C/GPIO, R2 live renderer/oracle, R3 weapon/HUD/
  projectile/36, R4 capture, R5–R6 should-fix, R7 P1.8, R8 re-review.
  Код не менялся.

- 2026-11-25: создана T-20261125-doom-m5: подробный план P1 —
  trigger matrix, двери 1/28/31/103/46, лифты 62/88, 36 turboLower,
  48 scroll, 9 donut, пол/камера, свет/урон/секреты, оружие/патроны,
  снаряды, HUD, переход; исправлена ошибка «8/13 — урон».

- 2026-11-25: создана T-20261125-doom-readability: ресёрч 1-bit
  Doom/SSD1306, Playdate, doom-nano, dither3d и pixel-art; план
  A–H, rubric, baseline и границы. Код не менялся.

- 2026-11-25: создана T-20261125-doom-video: методика GIF/MP4 из
  настоящего QEMU-кадра, один запуск на клип, буфер 32 кадра и явное
  ограничение; покадровый запуск QEMU отклонён как O(N²).

- 2026-11-25: создана T-20261125-doom-port по R-DOOM-1; GitHub issue #16
  переведён в `status:backlog` и дополнен Goal/DoD/Spec/Notes/Model.
  Scope — два полных уровня E1M1/E1M2, проверка на хосте и в QEMU.

- 2026-11-12: выполнена T-40 — восемь самостоятельных программ, QEMU, исправление гонки наблюдателя и повторный аудит; полный verify 264/0/0.

- 2026-11-12: выполнена T-39 — шесть builtins, terminal-flow и межпроцедурные IRQ-эффекты; полный verify 256/0/0, включая LLVM/ARM/QEMU. Стендовая часть T-14 остаётся отдельной.

- 2026-11-12: создана и выполнена T-38 — инвентаризация пробелов языка, 12 компиляционных проб и граф будущей реализации. Статусы прежних реализационных задач требуют отдельной сверки с их DoD.

- 2026-10-12: created T-1 to T-4 with R-RUNTIME-1, after the contract of
  the loading service was established and the runtime decisions recorded.
- 2026-10-29: marked T-2 done for the clang pipeline; created T-5..T-10
  from R-RUNTIME-2 (F427 standalone profile, IRQ/linker, `print`, compiler
  DWARF, no-debugger trap, physical button).
- 2026-10-29: marked T-9 done after the standalone no-debugger run;
  recorded `HFSR.DEBUGEVT` (not `FORCED`) and the genuine BusFault AC3.
- 2026-10-29: marked T-10 done after the physical button series; eight
  clean edges for four presses, active-low, RC debounce measured.
- 2026-10-30: marked T-11 done after the I2C1 scan and SSD1306 bring-up;
  created T-12 for the keypad/RTC/IMU mapping. Added T-13 for the
  one-flash-per-cold-boot limitation and the safe wrapper/recovery work.
- 2026-10-30: added T-14 after the `@critical` hardware probes 10-15;
  the C-model semantics are measured, compiler codegen and effect rules
  remain to be verified.
- 2026-10-30: marked T-12 done after the I2C1 map, keypad, RTC and IMU
  bring-up and the OLED+keypad bus mix; created T-15 for the remaining
  keypad ghosting, RTC drift and LSM9DS1 accelerometer-offset checks.
- 2026-10-30: marked T-15 done after the fixed keypad scan, 120 s RTC
  drift, alarm/SRAM/EEPROM checks and the IMU tilt test; created T-16
  for a known-good/replacement LSM9DS1 because X/Y stay saturated.
- 2026-11-03: created T-17 and the `MANUAL_RUN.md` procedure for the
  hardware regression of the reconstructed `sdk11m-probe` tree.
