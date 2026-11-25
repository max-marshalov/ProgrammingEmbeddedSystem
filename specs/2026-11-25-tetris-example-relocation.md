# R-SDK-TETRIS-2: Перенос примера Tetris в корневой `examples/`

Дата: 2026-11-25. Основание: [R-SDK-TETRIS-1](2026-11-12-sdk-tetris.md);
граница «продукт на Luch vs пример компилятора» зафиксирована в `AGENTS.md`.

## Problem

Игра Tetris лежит в `compiler/examples/tetris/` — внутри модуля компилятора:
8 файлов, 779 строк (README + 7 `.luch`). Это продукт для платы SDK-1.1M, а не
пример компилятора. Два следа:

- `compiler/src/test/kotlin/luch/firmware/TetrisExampleTest.kt` (73 строки,
  2 `@Test`) гоняет `game.self_test()`/`input.self_test()`, собирает ARM- и
  flash-прошивку. Это проверка игрового поведения и раскладки продукта в сьюте
  компилятора.
- `compiler/tools/qemu_examples.py` сканирует `compiler/examples/**/*.luch`
  (`:104`) и падает на 6 support-модулях тетриса — `bus.luch`, `display.luch`,
  `engine-check.luch`, `game.luch`, `input.luch`, `keypad.luch`:
  `RuntimeError: unclassified Luch source files` (`:111`). На этой базе это
  единственный известный источник ошибки инструмента.

Цель — вынести игру в корневой `examples/` рядом с `compiler/`, сохранить
историю файлов, перенести проверку в дерево примера и сделать `qemu_examples.py`
зелёным без правки кода.

## Goals

1. `compiler/examples/tetris/**` → `examples/tetris/**` через `git mv`;
   в `compiler/examples` не остаётся файлов тетриса.
2. Перенастроить README примера на запуск из корня репозитория
   (`compiler/dist`, `compiler/target`), поправить относительные ссылки.
3. Заменить `TetrisExampleTest` на `examples/tetris/tests/engine-check.sh`
   с тем же покрытием: хост O0/O2, ARM/QEMU, flash-сборка.
4. Обновить карту и владение: `README.md`, `AGENTS.md`, `compiler/README.md`.
5. `compiler/tools/qemu_examples.py --controls-only` завершается успешно
   без изменений в коде.

## Non-goals

- Не менять `.luch`-исходники, игровую логику, драйверы шины/дисплея/клавиатуры.
- Не расширять `qemu_examples.py` на корневой `examples/`: некоторые
  прикладные программы требуют `--profile` и не собираются host-обёрткой.
- Не переписывать историю: `tasks/`, `agent-memory/` остаются как есть.
- `docs/` — human-authored, не трогать.

## Repo context

- База: `main` == `origin/main` == `a3a936b`.
- На `main` нет корневого `examples/`; ветка создаёт его.
- В `compiler/examples` остаются примеры компилятора: `QEMU_RESULTS.md`,
  `control-builtins`, `hardware-tests`, `isr`, `language`, `led`, `main.luch`,
  `results`; вложенные `stdlib.luch` в подкаталогах не тронуты.
- В репозитории нет CI: и `mvnw verify`, и скрипты запускаются вручную.

## Inventory

Файлы (8): `README.md`, `bus.luch`, `display.luch`, `engine-check.luch`,
`game.luch`, `input.luch`, `keypad.luch`, `main.luch`. Симлинков, untracked
артефактов и `hardware-backups/` в дереве нет.

Правки внутри `examples/tetris/README.md`:

| Строка | Сейчас | После |
|---|---|---|
| 49 | «Из каталога `compiler`…» | «Из корня репозитория…» |
| 52 | `mkdir -p target/tetris` | `mkdir -p compiler/target/tetris` |
| 53–56 | `./dist/linux/luch/bin/luch examples/tetris/main.luch` | `./compiler/dist/linux/luch/bin/luch examples/tetris/main.luch` |
| 53–56 | `-o target/tetris/game-{flash,ram}.bin` | `-o compiler/target/tetris/game-{flash,ram}.bin` |
| 72 | `../../../experiments/sdk11m-probe/README.md` | `../../experiments/sdk11m-probe/README.md` |
| 74 | `dist/windows/luch/luch.exe` | `compiler/dist/windows/luch/luch.exe` |
| 75 | `[README компилятора](../../README.md)` | `[README компилятора](../../compiler/README.md)` |
| 83 | `program compiler/target/tetris/game-flash.bin` | без изменений |
| 95–107 | инструкции `TetrisExampleTest` и `mvnw -Dtest=TetrisExampleTest` | `sh examples/tetris/tests/engine-check.sh`, переменные `LUCH_LLVM_BIN`/`LUCH_QEMU` |
| 122 | `../../../research/2026-11-12-sdk-tetris.md` | `../../research/2026-11-12-sdk-tetris.md` |

Внешние правки:

- `compiler/README.md:7`: ссылка `examples/tetris/README.md` →
  `../examples/tetris/README.md`.
- `README.md` (карта): строка
  `| `examples/` | прикладные программы на Luch: [тетрис](examples/tetris/README.md) |`
  после строки `compiler/`.
- `AGENTS.md`: bullet владения `examples/` (продукт на Luch, компиляторные
  тесты и инструменты не зависят от его раскладки).
- Удалить `compiler/src/test/kotlin/luch/firmware/TetrisExampleTest.kt`.
- Добавить `examples/tetris/tests/engine-check.sh`.
- `compiler/tools/qemu_examples.py` — без изменений; после переноса `unknown`
  пуст, инструмент зелёный.

## Branch and workspace

```bash
git fetch origin
git worktree add -b chore/tetris-example-relocation /tmp/tetris-work origin/main
```

Работа не трогает `main`; бэкап-тег не нужен.

## Order

P0. План: этот файл; коммит `docs(specs): plan Tetris example relocation`.

P1. Перенос и пути: `git mv compiler/examples/tetris examples/tetris`, правки
README примера и `compiler/README.md`, строки в `README.md`/`AGENTS.md`.
Коммит `refactor(tetris): move the example to a root examples/ tree`.

P2. Проверка: удалить `TetrisExampleTest.kt`, добавить
`examples/tetris/tests/engine-check.sh`, обновить раздел «Проверка» в README,
changelog в R-SDK-TETRIS-1 (`updated`) и в этом файле (`implemented`).
Коммит `test(tetris): move the example check out of the compiler suite`.

P3. Фикс ссылки: `fix(tetris): correct the compiler README link after the move`
— `../../compiler/README.md` в README примера и синхронизация таблицы Inventory.

P2 зависит от путей P1; порядок обязателен.

## engine-check.sh

Интерфейс: `COMPILER` (по умолчанию
`$REPO/compiler/dist/linux/luch/bin/luch`, где `REPO` — корень репозитория,
вычисленный от каталога скрипта), `LUCH_LLVM_BIN` (без значения по умолчанию:
пустое значение даёт SKIP для QEMU и flash), `LUCH_QEMU`. Отсутствующий или
неисполняемый `COMPILER` — это `exit 1`, а не SKIP.

1. Хост: если есть `clang`, во временном каталоге скопировать `game.luch`,
   `input.luch` и сгенерировать `host.luch` с `game.self_test()` +
   `input.self_test()`; скомпилировать `host.luch` в IR, собрать с C-обёрткой
   для `-O0` и `-O2`, запустить, ожидать код 0; иначе печатать SKIP.
2. ARM/QEMU: если заданы `LUCH_LLVM_BIN` и `LUCH_QEMU`, скопировать
   `engine-check.luch` как `main.luch` (+ `game.luch`, `input.luch`),
   собрать `--profile qemu`, выполнить
   `compiler/runtime/tests/qemu_probe.py --state 2`.
3. Flash: если задан `LUCH_LLVM_BIN`, собрать `main.luch --profile flash`.
4. Код возврата 0 только если все применимые части прошли.

## Verification

1. `git log -1 --stat -M --grep='move the example to a root examples/ tree'` —
   8 renames; `git log --follow examples/tetris/main.luch`
   проходит через коммит переноса.
2. `find compiler -path compiler/target -prune -o -iname '*tetris*' -print` пусто
   (каталог сборки исключён: там остаются классы удалённого теста).
3. `git grep -n 'compiler/examples/tetris' -- . ':!specs/2026-11-25-tetris-example-relocation.md'`
   — только `agent-memory/sessions/2026-11-12-sdk-tetris/summary.md`.
4. `python3 compiler/tools/qemu_examples.py --controls-only` — exit 0.
5. `cd compiler && sh ./mvnw clean verify` без `LUCH_LLVM_BIN`/`LUCH_QEMU` и при
   наличии `clang` — 300 тестов, 0 fail, 69 skip
   (было 302/70: удалены 2 `@Test`, один из них env-gated).
6. После сборки пакета (`sh compiler/tools/build-app.sh`) и при наличии `clang`:
   `sh examples/tetris/tests/engine-check.sh` без env — host ok, ARM/flash SKIP;
   с `LUCH_LLVM_BIN`/`LUCH_QEMU` — QEMU `state=2`, flash собран.
7. Сборка по README: из корня
   `./compiler/dist/linux/luch/bin/luch examples/tetris/main.luch --profile flash|qemu ...`
   создаёт `compiler/target/tetris/*.bin` и `.elf`.
8. Ссылки: `examples/tetris/../../experiments/sdk11m-probe/README.md`,
   `examples/tetris/../../compiler/README.md`,
   `examples/tetris/../../research/2026-11-12-sdk-tetris.md` существуют.
9. `python3 agents-workflow/skills/spec-workflow/scripts/spec_index.py`.

## Risks and rollback

- Удаление двух тестов из сьюта: покрытие переносится в скрипт, который не
  запускается автоматически (CI нет). Альтернатива — одна правка пути
  (`Path.of("..","examples","tetris")`), но она оставляет продуктовый тест в
  `compiler/src/test`, что противоречит границе «продукт vs пример
  компилятора» (`AGENTS.md`).
- Если другая ветка параллельно добавляет строку `examples/` в `README.md` и
  bullet владения в `AGENTS.md`, ожидаются текстовые конфликты в этих файлах.
  Резолюция: union — обе строки остаются.
- Откат: `git worktree remove /tmp/tetris-work` и
  `git branch -D chore/tetris-example-relocation`; `main` не изменялся.

## Changelog

- 2026-11-25 — created — план переноса `compiler/examples/tetris` →
  `examples/tetris` на ветке от `main`: инвентарь правок, перенос проверки из
  сьюта компилятора в пример, порядок коммитов и verification.
- 2026-11-25 — implemented — дерево перенесено в `examples/tetris/`;
  `TetrisExampleTest` заменён на `examples/tetris/tests/engine-check.sh`
  (host O0/O2, ARM/QEMU, flash).
- 2026-11-25 — updated — исправлены фактические ошибки плана по ревью: размер
  удалённого теста, список `compiler/examples`, интерфейс скрипта, команды
  verification.
- 2026-11-25 — updated — план самодостаточен: убраны ссылки на чужую ветку и её
  файлы, которых на этой ветке нет.
