# T-20261206-zed-luch-grammar — Tree-sitter-грамматика и Zed-запросы для Luch

- **Status:** done
- **Spec:** R-ZED-1
- **Blocked by:** none
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Создать Tree-sitter-грамматику языка Luch и набор Zed-запросов, достаточных для
подсветки, сопоставления скобок, автоотступов и outline файлов `.luch`.

## Scope

- `zed-luch/tree-sitter-luch/grammar.js`, `src/`, `test/corpus/`.
- `zed-luch/languages/luch/{config.toml,highlights.scm,brackets.scm,indents.scm,outline.scm}`.
- Опционально `textobjects.scm`, `runnables.scm`.

## Plan

1. [x] Собрать корпус синтаксиса из `docs/language_spec.md` (целиком) и
   `examples/**/*.luch`: объявления, типы, выражения, операторы, атрибуты,
   builtins, импорты, `switch`, `for`, диапазоны.
2. [x] Написать `grammar.js`: комментарии, идентификаторы, литералы, атрибуты,
   builtins, типы (`ref`/`mref`, массивы, срезы), объявления, операторы,
   выражения с precedence/associativity.
3. [x] Сгенерировать `src/parser.c`; устранить конфликты и зафиксировать
   `conflicts`/`precedence` там, где ambiguity неизбежна.
4. [x] Написать `tree-sitter` corpus-тесты на все формы; отдельно — незакрытые
   конструкции и восстановление разбора.
5. [x] Написать `config.toml`: `name = "Luch"`, `grammar = "luch"`,
   `path_suffixes = ["luch"]`, `line_comments = ["// "]`, `tab_size = 4`,
   `brackets` с исключениями строк/комментариев.
6. [x] Написать `highlights.scm`, `brackets.scm`, `indents.scm`, `outline.scm`;
   проверить на примерах `examples/f4discovery-debug-lab/main.luch`, `examples/tetris/main.luch`,
   `examples/doom/src/main.luch`.
7. [x] Прогнать `tree-sitter generate` и `tree-sitter test`; записать команды и
   результат в отчёт задачи.
8. [x] Проверить в Zed подсветку, скобки, автоотступы и outline на трёх
   примерах.

## Current state (2026-12-24)

- `tree-sitter generate` проходит и воспроизводит сгенерированные файлы;
  `tree-sitter test` — 7/7.
- Корпус разбирает 96/97 файлов; единственный FAIL — намеренно невалидный
  `vscode-luch/test/invalid_main.luch`.
- Все четыре запроса проходят `tree-sitter query` на `examples/f4discovery-debug-lab/main.luch`.
- Грамматика разбирает `float` и обобщённые `#[cfg(...)]` как compat-формы,
  чтобы существующие файлы не ломались. Это не расширение языка.
- Инициализаторы структур используют `field: value`; варианты `enum` в
  объявлении идут без `::`; целые литералы поддерживают суффиксы
  `i8/i16/i32/u8/u16/u32`; `import` имеет fields.
- Zed-проверка выполнена: подсветка (включая имена атрибутов), скобки,
  автоотступы и outline проверены; скрипты `zed-luch/scripts/` не относятся
  к грамматике.

## Acceptance

- `tree-sitter generate` проходит без ошибок.
- `tree-sitter test` зелёный на корпусе; корпус покрывает весь синтаксис из
  `docs/language_spec.md`, а не только примеры.
- В Zed на трёх примерах видны подсветка, парные скобки, автоотступы и outline;
  комментарии и строки не ломают скобки. Проверено в Zed.
- Грамматика не добавляет в язык сущностей и не меняет `docs/`.

## Non-goals

- Семантический анализ, диагностика типов, LSP.
- Поддержка гипотетических будущих расширений языка.
- Публикация грамматики отдельным репозиторием.

## Final available checks (2026-12-24)

- `tree-sitter test`: 7/7.
- `tree-sitter parse`: 96/97 `.luch`; единственный FAIL —
  намеренно невалидный `vscode-luch/test/invalid_main.luch`.
- Все четыре `tree-sitter query` проходят на
  `examples/f4discovery-debug-lab/main.luch`.
- `tree-sitter highlight` окрашивает имя атрибута `isr` как `@attribute`
  без вложенного `@variable`; Zed UI проверен.
