# R-ZED-1: Расширение Zed для языка Luch (`.luch`)

Дата: 2026-12-06.
Статус: draft — план ожидает явного согласования пользователя.

Источники: `docs/language_spec.md`, `docs/requirements.md`, `docs/toolchain.md`,
`compiler/README.md` (все читаются целиком; `language_spec.md` и
`requirements.md` нестабильны, поэтому номера пунктов не цитируются).
Внешние контракты: документация Zed по language extensions, tasks и debugger
(<https://zed.dev/docs/extensions/languages>, <https://zed.dev/docs/tasks>,
<https://zed.dev/docs/debugger>, <https://zed.dev/docs/extensions/debugger-extensions>)
и GDB Debug Adapter Protocol
(<https://sourceware.org/gdb/current/onlinedocs/gdb.html/Debug-Adapter-Protocol.html>).

## Problem

У языка Luch есть компилятор, примеры и QEMU-профиль, но нет поддержки в
редакторе. В Zed файл `.luch` открывается как plain text: нет дерева разбора,
подсветки, сопоставления скобок, автоотступов, outline, задач сборки и запуска,
а отладка приходится собирать вручную из `gdb`/`openocd`/`qemu`.

Нужен воспроизводимый путь: открыть `.luch` в Zed, увидеть корректную подсветку
и структуру, собрать текущий файл, запустить прошивку в QEMU и подключить GDB по
TCP. При этом нельзя менять `docs/` и нельзя добавлять в язык новые сущности.

## Goals

- Дать Tree-sitter-грамматику, которая разбирает весь синтаксис Luch из
  `docs/language_spec.md`: ключевые слова, литералы, комментарии, атрибуты
  `#[...]`, builtins `@...`, типы, ссылки/срезы, массивы, структуры,
  перечисления, импорты, объявления, операторы и выражения с приоритетами.
- Дать Zed-запросы: `highlights.scm`, `brackets.scm`, `indents.scm`,
  `outline.scm` (при необходимости `textobjects.scm`/`runnables.scm`).
- Упаковать расширение Zed с языковой конфигурацией `.luch`; MVP без Rust-кода,
  если возможностей расширения хватает.
- Добавить repo-local `.zed/tasks.json` и helper-скрипты: сборка текущего файла
  в LLVM IR, сборка QEMU-прошивки, запуск в QEMU.
- Заложить отладку через встроенный GDB DAP Zed: attach к QEMU gdbstub по TCP,
  тот же контракт для OpenOCD/удалённого gdbstub.
- Зафиксировать решение по LSP: базовый LSP не требуется для целей этой задачи.

## Non-goals

- Изменения компилятора, языка, стандартной библиотеки, `docs/`.
- Полноценный LSP: автодополнение, go-to-definition, in-editor diagnostics,
  semantic tokens.
- Собственный DAP-адаптер или свой отладочный сервер.
- Публикация расширения и грамматики в маркетплейсе Zed и отдельном репозитории.
- Проверка отладки на физической плате SDK-1.1M (нужен стенд; оставляем
  документированный TCP-контракт).
- Изменение `.vscode/` и других редакторных конфигураций.

## Repo context и предлагаемая структура

Ветка: `feat/zed-integration`. Рабочее дерево на момент планирования чистое.

Предлагаемое размещение (код ещё не создан):

```
editors/zed-luch/
  extension.toml                 # id, name, version, [grammars.luch]
  languages/luch/
    config.toml                  # name, grammar, path_suffixes, comments, brackets
    highlights.scm
    brackets.scm
    indents.scm
    outline.scm
    textobjects.scm              # опционально
    runnables.scm                # опционально
  tree-sitter-luch/
    grammar.js
    src/parser.c                 # генерируется tree-sitter
    src/scanner.c                # только если понадобится
    test/corpus/*.txt
  scripts/
    luch-compile.sh
    luch-qemu-build.sh
    luch-qemu-run.sh
    luch-qemu-debug.sh
    luch-qemu-stop.sh
  README.md                      # установка dev-extension и env-переменные
.zed/
  tasks.json                     # repo-local задачи
  debug.json                     # repo-local GDB-конфигурации
```

Почему так:

- `editors/` не пересекается с `docs/`, `examples/` и `compiler/`; примеры
  остаются продуктами на Luch, а расширение — инструментом редактора.
- Грамматика лежит рядом с расширением и подключается локально через
  `file://`; для публикации её нужно вынести в отдельный git-репозиторий.
- `.zed/` в корне проекта даёт задачи и debug-конфигурации именно этому
  репозиторию; расширение не пытается навязывать задачи чужим проектам.

## Constraints and assumptions

- `docs/` — человеческий источник: не редактируется, не переформатируется,
  не дополняется. Все утверждения о синтаксисе берутся из него как из целого.
- Zed-расширение — git-репозиторий с `extension.toml`; грамматики регистрируются
  в `[grammars.<name>]` с `repository` и `rev`; для локальной разработки
  допускается `file://`.
- Подсветка/скобки/отступы/outline в Zed строятся на Tree-sitter-запросах;
  language server для них не обязателен.
- Базовый LSP **не требуется** по `docs/requirements.md`: документ требует
  формат диагностики компилятора и отладочную информацию DWARF с breakpoints,
  stepping и просмотром переменных, но не требует language server. LSP —
  отдельное возможное улучшение, не критерий этой задачи.
- Компилятор принимает **один корневой** файл. Для QEMU-профиля корень должен
  называться `main.luch` и содержать `fn main()` без параметров и результата.
  IR-режим допускает любой `.luch`.
- QEMU-профиль создаёт `firmware.bin` и соседний `firmware.elf`; `.elf` — носитель
  DWARF, `.bin` для GDB не подходит.
- Проверенный способ запуска QEMU в репозитории — `-M netduinoplus2` с загрузкой
  `.bin` через `-device loader` по адресам `0x00000000` и `0x20000000`.
- GDB DAP (GDB ≥ 14.1) для attach к удалённой цели принимает `program`,
  `request: attach` и `target`; `target` передаётся в `target remote`.
  Это закрывает QEMU (`127.0.0.1:<port>`), OpenOCD и удалённый gdbstub.
- Инструменты из `docs/toolchain.md`: `gdb` 18.1, `openocd` 0.12,
  `qemu-system-arm` 11.1, LLVM 23.1 для ARM-прошивки.
- По умолчанию gdbstub слушает только loopback; выставлять его в сеть без
  аутентификации нельзя.

## Proposed approach

### 1. Tree-sitter-грамматика и запросы

Покрыть в `grammar.js`:

- комментарии `//` и `/* ... */`, UTF-8 как есть;
- идентификаторы `[A-Za-z_][A-Za-z0-9_]*`; ключевые слова из
  `docs/language_spec.md`, `match` как зарезервированное слово;
- целые литералы: десятичные, `0x`, `0b`, `0o`, `_` между цифрами, суффиксы
  `i8/i16/i32/u8/u16/u32`;
- строковые литералы с `\\`, `\"`, `\n`, `\r`, `\t`; запрещённые escape-формы
  остаются ошибками разбора/диагностики, но не ломают дерево;
- атрибуты `#[isr(...)]`, `#[cfg(...)]` (синтаксис, без вычисления);
- builtins `@read_volatile_*`, `@write_volatile_*`, `@dmb`, `@dsb`, `@isb`,
  `@addr_of`, `@size_of`, `@len`, `@irq_save`, `@irq_restore`, `@trap`,
  `@unreachable`, оператор `@critical`;
- типы: скаляры, `str`, `void`, массивы `T[N]`, `ref T`, `mref T`,
  `ref T[N]`, `mref T[N]`, `ref [T]`, `mref [T]`, квалифицированные
  `alias.Type`;
- объявления `import ... as ...;`, `pub`, `const`, `static`, `let`, `struct`,
  `enum`, `fn`;
- операторы: выражение с `;`, `let`, присваивание, блок, `if`/`else`,
  `switch` с ветками `label | label => { ... }` и `_`, `while`, `for`
  с тремя частями, `break`, `continue`, `return`, `@critical`;
- выражения с приоритетами и ассоциативностью из спецификации, включая
  постфиксные `()`, `[]`, `.`, унарные `- ! ~ * ref mref`, `as`, арифметику,
  насыщающие `+|`/`-|`, битовые, сравнения, `&&`, `||`, диапазоны среза
  только внутри `[]` у `ref`/`mref`.

Запросы:

- `highlights.scm`: `@keyword`, `@type`, `@type.builtin`, `@function`,
  `@function.call`, `@variable`, `@variable.parameter`, `@property`,
  `@constant`, `@boolean`, `@number`, `@string`, `@string.escape`,
  `@comment`, `@attribute`, `@operator`, `@punctuation.bracket`,
  `@punctuation.delimiter`, `@label`/`@variant` для `switch` и enum;
- `brackets.scm`: `()`, `{}`, `[]`; строки и комментарии исключаются из
  авто-закрытия через `config.toml` (`not_in = ["string", "comment"]`);
- `indents.scm`: тела `fn`/`struct`/`enum`, блоки, ветки `switch`, продолжение
  выражений; `@indent`, `@start`, `@end`, `@outdent`;
- `outline.scm`: `fn`, `struct`, `enum`, `const`, `static`, `import`, поля
  и варианты — для symbol breadcrumb и outline;
- опционально `textobjects.scm` для `if`/`af` и `runnables.scm`, если Zed
  корректно поддерживает inline-run для `.luch` без LSP.

### 2. Упаковка расширения

- `extension.toml`: `id = "luch"`, `name`, `version`, `schema_version = 1`,
  `authors`, `description`, `repository`; `[grammars.luch]` с локальным
  `file://` для dev и с отдельным git-репозиторием для публикации.
- `languages/luch/config.toml`: `name = "Luch"`, `grammar = "luch"`,
  `path_suffixes = ["luch"]`, `line_comments = ["// "]`, `tab_size = 4`,
  `hard_tabs = false`, `brackets` для трёх пар, `word_characters` без `@`/`#`.
- MVP без Rust: language server и debug adapter не поставляются расширением.
  Rust-крейт добавляется только если Zed потребует код для задачи/локатора.
- Установка: `zed: install dev extension` на каталог `editors/zed-luch`;
  проверка на текущей версии Zed; при необходимости `WASI_SDK_PATH`.

### 3. Задачи `.zed/tasks.json`

Repo-local задачи, использующие переменные Zed (`$ZED_FILE`, `$ZED_DIRNAME`,
`$ZED_STEM`, `$ZED_WORKTREE_ROOT`) и helper-скрипты:

1. **Luch: compile current file to LLVM IR** — `luch "$ZED_FILE" -o
   .zed/build/<stem>.ll`; работает для любого `.luch`.
2. **Luch: build QEMU firmware** — `luch main.luch --profile qemu
   --llvm-bin "$LUCH_LLVM_BIN" -o .zed/build/firmware.bin`; если текущий файл
   не `main.luch`, задача явно сообщает, что QEMU-профиль требует корневой
   `main.luch` (или запускает корневой `main.luch` по документированному
   правилу).
3. **Luch: run in QEMU** — сначала build, затем `qemu-system-arm -M
   netduinoplus2 -display none -monitor none` с `-device loader` для
   `.zed/build/firmware.bin` по адресам `0x00000000` и `0x20000000`.
4. **Luch: start QEMU debug server** — `qemu-system-arm ... -S -gdb
   tcp:127.0.0.1:3333`, плюс stop-task/PID-файл.
5. **Luch: stop QEMU debug server** — корректно завершает процесс по PID.

Разрешение путей:

- `LUCH_BIN` — путь к `luch`/`luch.exe`; по умолчанию искать
  `compiler/dist/linux/luch/bin/luch` и `compiler/dist/windows/luch/luch.exe`.
- `LUCH_LLVM_BIN` — каталог LLVM 23.1 для ARM-профиля.
- `LUCH_QEMU` — путь к `qemu-system-arm`; по умолчанию `qemu-system-arm` в PATH.
- Вывод — только в игнорируемый `.zed/build/`; исходники не засоряются.

### 4. Задел под отладку GDB/DAP

`.zed/debug.json` (repo-local) с тремя конфигурациями:

- **Luch: debug QEMU (TCP)** — `adapter = "GDB"`, `request = "attach"`,
  `target = "127.0.0.1:3333"`, `program =
  "$ZED_WORKTREE_ROOT/.zed/build/firmware.elf"`, `build` = задача сборки
  QEMU-прошивки; перед сессией запускается QEMU с `-S -gdb tcp:...`.
- **Luch: debug board (OpenOCD TCP)** — тот же GDB attach, `target` из
  `LUCH_GDB_TARGET` (по умолчанию `127.0.0.1:3333`), документация по
  `openocd -f ...` и `.elf`.
- **Luch: debug remote gdbserver (TCP)** — attach к `host:port` для удалённой
  машины; только loopback/доверенная сеть, без публикации gdbstub.

Контракт:

- GDB ≥ 14.1; DAP-адаптер `GDB` встроен в Zed.
- `request: attach` + `target` = `target remote`; `program` задаёт same-build
  `.elf` с DWARF; `.bin` не используется.
- QEMU: `-S` останавливает CPU на reset, `-gdb tcp:127.0.0.1:3333` поднимает
  gdbstub; после старта Zed attach ставит breakpoint по строке `.luch`,
  выполняет step/next/backtrace и просмотр переменных в пределах возможностей
  DWARF.
- Физическая плата: OpenOCD поднимает gdbstub; DAP-контракт тот же, но проверка
  на стенде — отдельная задача вне этой спеки.

### 5. LSP

LSP не входит в MVP. Если позже понадобится диагностика в редакторе, это будет
отдельное расширение/сервер, оборачивающее вывод компилятора; текущая
спецификация его не проектирует и не требует. Для Zed без LSP остаются
доступны Tree-sitter-подсветка, скобки, отступы, outline и задачи.

## Alternatives considered

- **LSP-first.** Даёт диагностику и навигацию, но требует отдельного сервера,
  протокола и синхронизации с компилятором; для подсветки/скобок/отступов
  избыточен. Отклонено для MVP.
- **Собственный DAP-адаптер.** Позволяет учесть особенности Luch, но GDB DAP уже
  покрывает breakpoints/stepping/переменные и remote TCP; свой адаптер — лишний
  код и риск. Отклонено.
- **CodeLLDB вместо GDB.** Работоспособен, но `docs/toolchain.md` фиксирует GDB
  и OpenOCD; GDB DAP ближе к существующему стеку. Оставлено как альтернатива.
- **Запуск QEMU через `-kernel firmware.elf`.** Проще, но проверенный в
  репозитории путь — `-device loader` на двух адресах; выбираем его, чтобы
  совпадать с `qemu_probe.py`.
- **Грамматика как отдельный репозиторий сразу.** Усложняет старт; локальный
  `file://` достаточен для dev extension, публикация — позже.

## Risks and mitigations

| Риск | Смягчение |
|---|---|
| Конфликты грамматики (`ref [T]`, `T[N]`, `switch` labels, диапазоны) | Корпус из `docs/language_spec.md` и `examples/`; `tree-sitter generate` + `test`; precedence/conflicts документируются в `grammar.js`. |
| Zed API/формат расширения меняются | Проверять по текущей документации и dev-install; MVP без Rust снижает поверхность. |
| GDB DAP не принимает remote `target` в текущей версии | Проверить на GDB ≥14.1; fallback — `.gdbinit`/CLI-скрипт и документированный ручной attach. |
| QEMU остаётся после detach | Отдельная stop-task, PID-файл, `trap` в debug-скрипте. |
| Открытый gdbstub в сети | Bind на `127.0.0.1`, предупреждение в README, не публиковать порт. |
| `.bin` вместо `.elf` в GDB | Жёстко указывать `firmware.elf` в debug-конфигурации; `.bin` — только для QEMU loader. |
| Задачи зависят от локальных путей | Env-переменные `LUCH_BIN`, `LUCH_LLVM_BIN`, `LUCH_QEMU`; автопоиск в `compiler/dist`. |

## Verification plan

1. **Грамматика:** `tree-sitter generate`; `tree-sitter test` на корпусе,
   покрывающем все формы из `docs/language_spec.md` и файлы `examples/`.
2. **Zed smoke:** установить dev extension; открыть `examples/main.luch`,
   `examples/tetris/main.luch`, `examples/doom/src/main.luch`; проверить
   подсветку, скобки, отступы, outline, комментарии.
3. **Задачи:** из корня репозитория выполнить IR-задачу для произвольного
   `.luch`; QEMU-задачу для `examples/main.luch`; проверить появление
   `firmware.bin`/`firmware.elf` и запуск `netduinoplus2`.
4. **Отладка:** `qemu-system-arm ... -S -gdb tcp:127.0.0.1:3333`, затем
   Zed `debugger: start` → конфигурация «Luch: debug QEMU (TCP)»; поставить
   breakpoint по строке `main.luch`, проверить остановку, step, backtrace,
   переменные. Повторить attach к `target`, заданному через
   `LUCH_GDB_TARGET`.
5. **Гигиена:** `git diff -- docs/` пуст; сгенерированные `.zed/build/` и
   индексы не попадают в коммит; `tasks/INDEX.md`, `specs/INDEX.md`,
   `agent-memory/LATEST.md` перегенерированы скриптами.

## Acceptance criteria

- Существует `editors/zed-luch` с `extension.toml`, `languages/luch/config.toml`
  и запросами; Zed распознаёт `.luch` как `Luch`.
- `tree-sitter generate` и `tree-sitter test` проходят; корпус покрывает
  ключевые слова, литералы, атрибуты, builtins, типы, ссылки/срезы, массивы,
  структуры, enum, import, объявления, операторы, `switch`, `for`, диапазоны.
- В Zed на примерах работают подсветка, сопоставление скобок, автоотступы и
  outline.
- `.zed/tasks.json` содержит задачи компиляции текущего файла в IR, сборки
  QEMU-прошивки и запуска в QEMU; пути разрешаются через env и не содержат
  абсолютных путей пользователя.
- `.zed/debug.json` содержит GDB attach-конфигурацию для QEMU по TCP и для
  удалённого gdbstub; breakpoint по строке `.luch` срабатывает, step и
  backtrace работают.
- В спеке и README расширения зафиксировано: базовый LSP не требуется;
  `.bin` не используется для DWARF; gdbstub по умолчанию только loopback.
- `docs/` не изменён; локальные индексы перегенерированы; задачи переведены в
  `done` только после проверки.

## Changelog

- 2026-12-06 — created — план расширения Zed: Tree-sitter-грамматика и запросы,
  упаковка dev extension, `.zed/tasks.json` для IR/QEMU, GDB DAP attach по TCP,
  решение «LSP не требуется» и критерии приёмки. Код не создавался.

- 2026-12-12 — updated — для нижнего пункта задания используем существующие
  DWARF Luch и QEMU gdbstub. Отдельная задача Zed собирает исходник с `-g`,
  запускает QEMU и публикует ELF сеанса. Конфигурация GDB подключается по TCP
  после сообщения о готовности. Приёмка в Zed отрабатывается отдельно от
  подсветки и грамматики.

- 2026-12-19 — updated — задачи Zed используют `python3` и таймаут сборки,
  GDB выбирается через PATH или пользовательскую настройку, а
  `LUCH_DEBUG_ROOT` включает относительные пути DWARF для проекта.
