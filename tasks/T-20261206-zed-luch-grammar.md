# T-20261206-zed-luch-grammar — Tree-sitter-грамматика и Zed-запросы для Luch

- **Status:** backlog
- **Spec:** R-ZED-1
- **Blocked by:** согласование плана R-ZED-1
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Создать Tree-sitter-грамматику языка Luch и набор Zed-запросов, достаточных для
подсветки, сопоставления скобок, автоотступов и outline файлов `.luch`.

## Scope

- `editors/zed-luch/tree-sitter-luch/grammar.js`, `src/`, `test/corpus/`.
- `editors/zed-luch/languages/luch/{config.toml,highlights.scm,brackets.scm,indents.scm,outline.scm}`.
- Опционально `textobjects.scm`, `runnables.scm`.

## Plan

1. [ ] Собрать корпус синтаксиса из `docs/language_spec.md` (целиком) и
   `examples/**/*.luch`: объявления, типы, выражения, операторы, атрибуты,
   builtins, импорты, `switch`, `for`, диапазоны.
2. [ ] Написать `grammar.js`: комментарии, идентификаторы, литералы, атрибуты,
   builtins, типы (`ref`/`mref`, массивы, срезы), объявления, операторы,
   выражения с precedence/associativity.
3. [ ] Сгенерировать `src/parser.c`; устранить конфликты и зафиксировать
   `conflicts`/`precedence` там, где ambiguity неизбежна.
4. [ ] Написать `tree-sitter` corpus-тесты на все формы; отдельно — незакрытые
   конструкции и восстановление разбора.
5. [ ] Написать `config.toml`: `name = "Luch"`, `grammar = "luch"`,
   `path_suffixes = ["luch"]`, `line_comments = ["// "]`, `tab_size = 4`,
   `brackets` с исключениями строк/комментариев.
6. [ ] Написать `highlights.scm`, `brackets.scm`, `indents.scm`, `outline.scm`;
   проверить на примерах `examples/main.luch`, `examples/tetris/main.luch`,
   `examples/doom/src/main.luch`.
7. [ ] Прогнать `tree-sitter generate` и `tree-sitter test`; записать команды и
   результат в отчёт задачи.

## Acceptance

- `tree-sitter generate` проходит без ошибок.
- `tree-sitter test` зелёный на корпусе; корпус покрывает весь синтаксис из
  `docs/language_spec.md`, а не только примеры.
- В Zed на трёх примерах видны подсветка, парные скобки, автоотступы и outline;
  комментарии и строки не ломают скобки.
- Грамматика не добавляет в язык сущностей и не меняет `docs/`.

## Non-goals

- Семантический анализ, диагностика типов, LSP.
- Поддержка гипотетических будущих расширений языка.
- Публикация грамматики отдельным репозиторием.
