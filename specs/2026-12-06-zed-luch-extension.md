# R-ZED-1: Расширение Zed для языка Luch (`.luch`)

Дата: 2026-12-06; обновлено: 2026-12-14.
Статус: approved — план согласован пользователем 2026-12-14, реализация начата.

Источники: `docs/language_spec.md`, `docs/requirements.md`, `docs/toolchain.md`,
`compiler/README.md`, `compiler/src/main/antlr/LuchBase.g4`,
`vscode-luch/client/{server.js,extension.js,diagnostics.js}`,
`vscode-luch-debug/`, `.vscode/{tasks.json,launch.json}`,
`compiler/tools/luch_debug.py`, `examples/**/*.luch`.
`language_spec.md` и `requirements.md` нестабильны, поэтому ссылки на них даются
на документ целиком.

Внешние контракты: Zed language extensions, tasks, debugger и debugger
extensions (<https://zed.dev/docs/extensions/languages>,
<https://zed.dev/docs/tasks>, <https://zed.dev/docs/debugger>,
<https://zed.dev/docs/extensions/debugger-extensions>), GDB DAP
(<https://sourceware.org/gdb/current/onlinedocs/gdb.html/Debug-Adapter-Protocol.html>).

## Problem

У языка Luch есть компилятор, примеры, QEMU-профиль, VS Code LSP и собственный
VS Code debug adapter, но нет поддержки в Zed. Файл `.luch` открывается как
plain text: нет дерева разбора, подсветки, скобок, автоотступов, outline,
перехода к определению, задач сборки и запуска, а отладка собирается вручную из
`gdb`/`openocd`/`qemu`.

Нужен воспроизводимый путь: открыть `.luch` в Zed, получить подсветку и
структуру, перейти к определению, увидеть диагностику компилятора, собрать
текущий файл/QEMU-прошивку и подключить GDB к QEMU или OpenOCD. `docs/` не
меняется; новые сущности языка не добавляются.

## Goals

- Дать Tree-sitter-грамматику, которая разбирает синтаксис Luch из
  `docs/language_spec.md`: ключевые слова, литералы, комментарии, атрибуты
  `#[...]`, builtins `@...`, типы, ссылки/срезы, массивы, структуры,
  перечисления, импорты, объявления, операторы и выражения с приоритетами.
- Дать Zed-запросы `highlights.scm`, `brackets.scm`, `indents.scm`,
  `outline.scm`.
- Упаковать расширение в корневом `zed-luch/` с Rust-методом
  `language_server_command`.
- Подключить существующий LSP из `vscode-luch/client/server.js` через отдельную
  обёртку, не меняя сам сервер. Обёртка добавляет `definitionProvider` и
  `textDocument/definition`.
- Добавить repo-local `.zed/tasks.json` с реальными командами сборки и запуска.
- Добавить repo-local `.zed/debug.json` с GDB DAP attach к QEMU/OpenOCD;
  управляемый QEMU запускается через `compiler/tools/luch_debug.py --serve`.

## Non-goals

- Изменения компилятора, языка, стандартной библиотеки, `docs/`.
- Изменение `vscode-luch/client/server.js` и других существующих
  VS Code-расширений.
- Собственный DAP-адаптер или перенос Live Expressions/кастомных панелей
  `vscode-luch-debug` в Zed.
- Полноценный семантический LSP: типы, references, rename, semantic tokens.
- Публикация расширения и грамматики в маркетплейсе Zed и отдельном
  git-репозитории.
- Проверка отладки на физической плате SDK-1.1M без стенда.
- Изменение `.vscode/` и других редакторных конфигураций.

## Repo context и структура

Ветка: `feat/zed-integration`.

```
zed-luch/
  extension.toml                 # id, name, version, schema_version, grammars, LSP
  Cargo.toml
  src/lib.rs                     # zed::Extension::language_server_command
  README.md                      # установка, prerequisites, ограничения
  languages/luch/
    config.toml
    highlights.scm
    brackets.scm
    indents.scm
    outline.scm
  tree-sitter-luch/
    grammar.js
    tree-sitter.json
    src/parser.c                 # генерируется tree-sitter
    test/corpus/*.txt
  server/
    proxy.js                     # отдельная LSP-обёртка
    test/definition.test.js
.zed/
  tasks.json
  debug.json
```

Почему так:

- `zed-luch/` в корне — требование пользователя; `editors/` из первой редакции
  больше не используется.
- LSP-обёртка лежит в расширении, а существующий `vscode-luch` остаётся
  нетронутым; VS Code продолжает работать по-старому.
- `.zed/` в корне даёт задачи и debug-конфигурации именно этому репозиторию.
- Грамматика лежит рядом с расширением и подключается локально через
  `file://`; для публикации её нужно вынести в отдельный git-репозиторий.

## Constraints and assumptions

- `docs/` — человеческий источник: не редактируется, не переформатируется,
  не дополняется. Все утверждения о синтаксисе берутся из него как из целого.
- Zed 1.32.0 (2026-12-09) использует `zed_extension_api` 0.8.0. В `Cargo.toml`
  фиксируется 0.8.0; если на crates.io версия ещё не опубликована, сборка
  фиксирует это и использует совместимый git-tag `v1.32.0`.
- Для локальной разработки грамматика подключается через `file://` в
  `[grammars.luch]`; публикация — отдельный git-репозиторий с `rev`.
- Существующий LSP-сервер требует `vscode-luch/node_modules` и собранный
  `compiler/target/compiler-0.1.0-SNAPSHOT.jar`. Без JAR диагностика
  отключается, но completion/hover/symbols/definition работают.
- LSP-сервер запускается как `node <root>/vscode-luch/client/server.js --stdio`;
  `createConnection` сам определяет stdio. VS Code использует IPC и не
  затрагивается.
- `workspace/configuration` в Zed может вернуть `null`; сервер уже умеет искать
  JAR по workspace folders, поэтому это не блокирует базовые функции.
- GDB DAP встроен в Zed; для remote target используется `request: attach`,
  `target` и `program` (same-build `.elf` с DWARF). `.bin` для GDB не
  используется.
- `compiler/tools/luch_debug.py --serve 3334` поднимает QEMU с gdbstub на
  loopback и печатает фактический порт. Для OpenOCD используется внешний
  gdbstub на `127.0.0.1:3333`.
- `docs/language_spec.md` не содержит `float`, но текущий компилятор и примеры
  используют `float`/float-литералы. Грамматика разбирает эту форму для
  совместимости с существующими файлами; это не предложение расширить язык.
- `#[cfg(...)]` используется в `examples/doom`, хотя `docs/language_spec.md`
  описывает только `isr`. Грамматика разбирает атрибуты обобщённо; вычисление
  `cfg` остаётся за компилятором.
- Компилятор принимает один корневой файл. QEMU-профиль требует корневой
  `main.luch` с `fn main()`; `.elf` пишется рядом с `.bin`.

## Proposed approach

### 1. Tree-sitter-грамматика и запросы

Покрыть в `grammar.js`:

- комментарии `//` и `/* ... */`, UTF-8;
- идентификаторы `[A-Za-z_][A-Za-z0-9_]*`; ключевые слова, `_`, `match`;
- целые литералы: десятичные, `0x`, `0b`, `0o`, `_` между цифрами, суффиксы
  `i8/i16/i32/u8/u16/u32`;
- строковые литералы с escapes; неизвестные escapes не ломают дерево;
- атрибуты `#[isr(...)]` и обобщённые `#[cfg(all(profile = "qemu", ...))]`;
- builtins `@...` и оператор `@critical`;
- типы: скаляры, `str`, `void`, `float` (compat), массивы `T[N]`, `ref T`,
  `mref T`, `ref T[N]`, `mref T[N]`, `ref [T]`, `mref [T]`,
  квалифицированные `alias.Type`;
- объявления `import ... as ...;`, `pub`, `const`, `static`, `let`, `struct`,
  `enum`, `fn`;
- операторы: выражение с `;`, `let`, присваивание, блок, `if`/`else`,
  `switch` с ветками `label | label => { ... }` и `_`, `while`, `for`,
  `break`, `continue`, `return`, `@critical`;
- выражения с приоритетами и ассоциативностью из спецификации, включая
  постфиксные `()`, `[]`, `.`, унарные `- ! ~ * ref mref`, `as`, арифметику,
  насыщающие `+|`/`-|`, битовые, сравнения, `&&`, `||`, диапазоны среза
  внутри `[]`.

Запросы:

- `highlights.scm`: keywords, types, builtins, functions, parameters, fields,
  constants, booleans, numbers, strings, comments, attributes, operators,
  punctuation, variants/labels.
- `brackets.scm`: `()`, `{}`, `[]`; строки и комментарии не участвуют в
  авто-закрытии.
- `indents.scm`: тела `fn`/`struct`/`enum`, блоки, `switch`, продолжение
  выражений.
- `outline.scm`: `fn`, `struct`, `enum`, `const`, `static`, `import`, поля и
  варианты.

### 2. Упаковка расширения

- `extension.toml`: `id = "luch"`, `name`, `version`, `schema_version = 1`,
  `authors`, `description`, `repository`; `[grammars.luch]`;
  `[language_servers.luch-lsp]` с `languages = ["Luch"]`.
- `languages/luch/config.toml`: `name = "Luch"`, `grammar = "luch"`,
  `path_suffixes = ["luch"]`, `line_comments = ["// "]`, `tab_size = 4`,
  `hard_tabs = false`, `brackets` для трёх пар.
- `Cargo.toml` + `src/lib.rs`: `language_server_command` возвращает
  `zed::Command` с `node` и абсолютным путём
  `<worktree>/zed-luch/server/proxy.js`, аргумент `--stdio`.
- Расширение не поставляет debug adapter; отладка идёт через встроенный GDB
  DAP и `.zed/debug.json`.

### 3. Отдельная LSP-обёртка

`zed-luch/server/proxy.js`:

- запускает `vscode-luch/client/server.js --stdio` как дочерний процесс;
- читает/пишет JSON-RPC с `Content-Length` без внешних зависимостей;
- пересылает все сообщения клиент↔сервер;
- на `initialize` патчит ответ, добавляя `definitionProvider: true`;
- сам обрабатывает `textDocument/definition`: находит слово под курсором,
  ищет объявление в текущем документе, открытых документах и `.luch` файлах
  workspace; возвращает `Location` или `null`;
- ведёт учёт `didOpen`/`didChange`/`didClose` с полным текстом (сервер
  использует `change: 1`);
- не меняет `vscode-luch/client/server.js`.

Тест `zed-luch/server/test/definition.test.js` поднимает обёртку, открывает
документ, создаёт соседний `shared.luch`, запрашивает определение и проверяет
`uri`/`range`; второй тест проверяет synthetic `initialize` и определение при
недоступном LSP-сервере.

### 4. `.zed/tasks.json`

Repo-local задачи с `cwd = "$ZED_WORKTREE_ROOT"`:

1. **Luch: compile current file to LLVM IR** — `java -jar
   compiler/target/compiler-0.1.0-SNAPSHOT.jar "$ZED_FILE" -o
   .zed/build/<stem>.ll`.
2. **Luch: build QEMU firmware** — `java -jar ... main.luch --profile qemu -g
   --runtime compiler/runtime -o .zed/build/firmware.bin`; проверяет
   `firmware.elf`.
3. **Luch: start QEMU debug server** — `python3 compiler/tools/luch_debug.py
   .zed/build/firmware.elf --serve 3334`; gdbstub только loopback.
4. **Luch: start OpenOCD** — документированная команда для выбранного
   конфига; gdbstub `127.0.0.1:3333`.
5. **Luch: stop QEMU debug server** — завершение процесса по шаблону
   командной строки (`luch_debug.py --serve 3334` и `qemu-system-arm`).

Пути настраиваются через `LUCH_JAR`, `LUCH_LLVM_BIN`, `LUCH_QEMU`,
`LUCH_OPENOCD`; абсолютных путей пользователя в задачах нет. Вывод — в
игнорируемый `.zed/build/`.

### 5. `.zed/debug.json`

Четыре GDB attach-конфигурации:

- **Luch: debug QEMU (TCP)** — `adapter = "GDB"`, `request = "attach"`,
  `target = "127.0.0.1:3334"`, `program =
  "$ZED_WORKTREE_ROOT/.zed/build/firmware.elf"`, `build` = QEMU build task.
- **Luch: attach to QEMU (TCP)** — `adapter = "GDB"`, `request = "attach"`,
  `target = "127.0.0.1:3335"`, `program =
  "$ZED_WORKTREE_ROOT/.zed/build/tcp/firmware.elf"` (через `compiler/tools/luch_zed.py`).
- **Luch: attach to F4 Discovery (OpenOCD)** — `target =
  "127.0.0.1:3333"`, same-build `f4discovery-debugger.elf`.
- **Luch: attach to F4 Discovery debug lab (OpenOCD)** — тот же target,
  `debug-lab.elf`.

Перед attach пользователь запускает соответствующую задачу `start ... debug
server`. GDB DAP не управляет QEMU/OpenOCD сам. Все target-адреса — loopback;
для удалённого gdbstub конфигурацию нужно скопировать и осознанно заменить
адрес.

## Alternatives considered

- **Изменить общий `vscode-luch/client/server.js`.** Проще для кода, но
  затрагивает существующее VS Code-расширение. Пользователь выбрал отдельную
  обёртку; отклонено.
- **Скопировать сервер в `zed-luch`.** Дублирование и расхождение с
  `vscode-luch`; отклонено в пользу прокси.
- **Собственный DAP-адаптер.** Сохранил бы Live Expressions, но требует
  `get_dap_binary`, DAP-реализации и сопровождения. Для первой версии
  отклонено; GDB DAP покрывает breakpoints/stepping/переменные.
- **Zed без LSP.** Не выполняет требование Go to Definition; отклонено.
- **QEMU через `-kernel firmware.elf`.** Проще, но проверенный путь —
  `-device loader` на `0x00000000` и `0x20000000`; сохраняем его.
- **Грамматика сразу отдельным репозиторием.** Усложняет старт; локальный
  `file://` достаточен для dev extension.

## Risks and mitigations

| Риск | Смягчение |
|---|---|
| Конфликты грамматики (`ref [T]`, `T[N]`, `switch` labels, диапазоны) | Корпус из `docs/language_spec.md` и примеров; `tree-sitter generate` + `test`; precedence/conflicts документируются. |
| Несовпадение версии `zed_extension_api` с Zed | Версия зафиксирована в `Cargo.toml` (`0.7.0`, Zed 1.32.0+); README документирует минимум. |
| LSP-обёртка рассинхронизируется с сервером | Прокси пересылает всё, кроме `initialize`/definition; тест на реальном сервере. |
| `workspace/configuration` не поддерживается Zed | Сервер ищет JAR по workspace folders; диагностика отключается только при отсутствии JAR. |
| QEMU остаётся после detach | `--serve` в отдельной задаче; stop-задача завершает `luch_debug.py` и `qemu-system-arm` по шаблону командной строки. |
| Открытый gdbstub в сети | Bind на `127.0.0.1`, предупреждение в README. |
| `.bin` вместо `.elf` в GDB | Жёстко указывать `firmware.elf` в debug-конфигурации. |
| Расхождение `docs` и компилятора (`float`, `cfg`) | Грамматика разбирает compat-формы; спецификация фиксирует расхождение, `docs/` не меняется. |
| Среда без Zed/QEMU для воспроизведения smoke-тестов | Автоматизированы `tree-sitter`, Node и DWARF-проверки; Zed/QEMU/GDB smoke проверены в окружении пользователя. |

## Verification plan

1. **Грамматика:** `tree-sitter generate`; `tree-sitter test` на корпусе,
   покрывающем ключевые формы из `docs/language_spec.md` и примеры.
2. **LSP-обёртка:** `node zed-luch/server/test/definition.test.js`; проверить
   `initialize` с `definitionProvider`, переход в соседний файл, отсутствие
   изменений в `vscode-luch/client/server.js`.
3. **Zed smoke:** установить dev extension из `zed-luch/`; открыть
   `examples/f4discovery-debug-lab/main.luch`, `examples/tetris/main.luch`,
   `examples/doom/src/main.luch`; проверить подсветку, скобки, отступы,
   outline, Go to Definition и диагностику (при наличии JAR).
4. **Задачи:** IR-задача для произвольного `.luch`; QEMU build/run для
   корневого `main.luch`; проверить `.bin`/`.elf` и `netduinoplus2`.
5. **Отладка:** `luch_debug.py --serve 3334`, Zed GDB attach, breakpoint по
   строке `.luch`, step/backtrace; повторить attach к OpenOCD.
6. **Гигиена:** `git diff -- docs/` пуст; `.zed/build/` игнорируется;
   `tasks/INDEX.md`, `specs/INDEX.md`, `agent-memory/LATEST.md` перегенерированы.

## Acceptance criteria

- Существует `zed-luch/` с `extension.toml`, `Cargo.toml`, `src/lib.rs`,
  `languages/luch/config.toml` и запросами; Zed распознаёт `.luch` как `Luch`.
- `tree-sitter generate` и `tree-sitter test` проходят; корпус покрывает
  ключевые слова, литералы, атрибуты, builtins, типы, ссылки/срезы, массивы,
  структуры, enum, import, объявления, операторы, `switch`, `for`, диапазоны.
- В Zed работают подсветка, скобки, автоотступы, outline и Go to Definition.
- LSP-обёртка запускает существующий сервер без его изменения; диагностика
  работает при наличии JAR.
- `.zed/tasks.json` содержит IR, QEMU build, запуск QEMU и остановку; пути
  разрешаются через env.
- `.zed/debug.json` содержит GDB attach для QEMU и OpenOCD; используется
  `.elf`, не `.bin`.
- `docs/` не изменён; задачи и локальные индексы обновлены.

## Changelog

- 2026-12-06 — created — план расширения Zed: Tree-sitter-грамматика и запросы,
  упаковка dev extension, `.zed/tasks.json` для IR/QEMU, GDB DAP attach по TCP,
  решение «LSP не требуется» и критерии приёмки. Код не создавался.

- 2026-12-12 — updated — для нижнего пункта задания используем существующие
  DWARF Luch и QEMU gdbstub. Отдельная задача Zed собирает исходник с `-g`,
  запускает QEMU и публикует ELF сеанса. Конфигурация GDB подключается по TCP
  после сообщения о готовности. Приёмка в Zed отрабатывается отдельно от
  подсветки и грамматики.

- 2026-12-14 — updated — план согласован. Корневой `zed-luch/` вместо
  `editors/zed-luch/`; LSP подключён отдельной обёрткой без изменения
  `vscode-luch`; добавлен Go to Definition; отладка через встроенный GDB DAP и
  `luch_debug.py --serve`; зафиксированы Zed 1.32.0/API 0.8.0, prerequisites и
  compat-разбор `float`/`cfg`.
- 2026-12-14 — implementation started — созданы грамматика и corpus-тесты
  (5/5), запросы, manifest/Rust-шим, LSP-прокси и тест Go to Definition,
  `.zed/tasks.json`, `.zed/debug.json` и скрипты задач. Доступные проверки
  (`tree-sitter`, Node) зелёные; Zed smoke и GDB-сессия требуют внешнего
  окружения.

- 2026-12-15 — verification (available) — подтверждены `tree-sitter test`
  (5/5), `tree-sitter parse` (92/93, ожидаемый FAIL), четыре query и
  `node zed-luch/server/test/definition.test.js` (2/2); TOML/JSON и `bash -n`
  валидны. Zed dev-install/UI, задачи и GDB attach остаются внешними
  блокерами: нет `cargo`, `zed`, JAR, LLVM 23.1, QEMU/GDB/OpenOCD.

- 2026-12-19 — updated — задачи Zed используют `python3` и таймаут сборки,
  GDB выбирается через PATH или пользовательскую настройку, а
  `LUCH_DEBUG_ROOT` включает относительные пути DWARF для проекта.
- 2026-12-20 — merged — сохранены профили расширения Zed, OpenOCD и RTOS.
  Python-задачи QEMU используют порт 3335 и собственный ELF в .zed/build/tcp.

- 2026-12-23 — review fixes — устранены замечания PR #29: обновлён `extension.toml`, поправлены отступы `switch`, приоритеты операторов/литералы в грамматике, порядок captures в `highlights.scm`, incremental `didChange` и проверка длины в LSP-прокси, поиск `clang` в `PATH` и синхронизированы статусы задач.
- 2026-12-24 — fixed — `highlights.scm` захватывает `identifier` внутри `attribute_name` как `@attribute`, чтобы имя атрибута не перекрашивалось общим правилом `(identifier) @variable`.
- 2026-12-24 — docs — синхронизированы статусы задач и проверок, версия API в рисках; грамматика закреплена на commit SHA, ссылка `tree-sitter.json` исправлена на репозиторий проекта.
