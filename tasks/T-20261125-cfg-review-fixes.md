# T-20261125-cfg-review-fixes: Исправление замечаний review условной компиляции

Status: done. Specs: R-CFG-1, R-CFG-2, EXT-CFG-1.
Why: второй независимый review ветки `feat/conditional-compilation` вернул
`request changes`: одно расхождение CLI-контракта, два неверных правила в
спецификациях, четыре edge case в разрешении модулей и набор устаревших
утверждений/пробелов в тестах.

## Scope

Входит:

- `compiler/src/main/kotlin/luch/Main.kt` — usage `-o`.
- `compiler/src/main/kotlin/luch/ModuleResolver.kt` — root self-import,
  `name -> canonical`, атрибуты импортов, `Files.isRegularFile`.
- `compiler/src/main/kotlin/luch/Checker.kt` — только если проверка атрибутов
  импортов останется в checker-е; предпочтительно проверять в resolver.
- `compiler/src/test/kotlin/luch/CfgTest.kt`,
  `ModuleCheckerTest.kt`, `AttributeFrontendTest.kt`, `CompilerTest.kt`,
  `ModuleCliTest.kt`.
- `compiler/README.md`, `specs/2026-11-12-modules.md`,
  `specs/2026-11-25-conditional-compilation.md`,
  `specs/2026-11-25-cfg-imported-modules.md`,
  `specs/extensions/EXT-CFG-1.md`, `specs/extensions/README.md`.

Не входит:

- новые возможности `cfg`, изменение принятой семантики профилей/фич;
- Doom-порт и его примеры;
- `docs/` — по правилу репозитория не редактируется;
- push и PR.

## План

### 1. Зафиксировать контракт в спецификациях

- [ ] `compiler/README.md`: заменить «импорты относительно каталога корневого
      файла» на двухбазовый поиск (каталог импортирующего модуля, затем корень;
      `stdlib` — только корень); исправить «соседний `stdlib.luch`».
- [ ] `EXT-CFG-1.md`: исправить правило `main` — ошибка у **активной** `main` в
      импортированном модуле, `cfg`-удалённая ошибки не даёт.
- [ ] `EXT-CFG-1.md`: ограничение «непустая строка без ведущего `-`» оставить
      только для CLI `--feature`; значения предиката — произвольные строки.
- [ ] `EXT-CFG-1.md`: заменить `proposed`-документ в README с «нормативного» на
      «предложение, ожидает review»; убрать несуществующий «явный список фич».
- [ ] R-CFG-1/R-CFG-2/EXT-CFG-1: указать фактическое место фильтрации —
      корень до `ModuleResolver`, импортируемые модули внутри него; добавить
      ссылки R-CFG-1 ↔ R-CFG-2 и строку R-CFG-2 в `extensions/README.md`.
- [ ] `specs/2026-11-12-modules.md`: квалифицировать совместимость (затенение
      меняет разрешение, расходящиеся имена дают `DUPLICATE_MODULE_NAME`),
      исправить fragment-mode, добавить `cfg`-стадии в порядок обработки,
      обновить line-reference/счётчик тестов, описать новый diagnostic.
- [ ] R-CFG-2: исправить утверждение о тесте с отсутствующим файлом; сузить
      кэширование ошибок до parse/cfg; уточнить diamond-семантику «ребро не
      читает файл, но файл может быть прочитан по другому ребру»; исправить
      «обрывает разрешение» на «завершает до `collect`, остаток обхода может
      добавить диагностики».
- [ ] R-CFG-1: добавить контракт для пустых `all()`/`any()`, trailing comma,
      `UNKNOWN_ATTRIBUTE` на не-function, silent-false для `feature`; уточнить
      `MISSING_MAIN` только для режима программы; исправить нотацию профилей.
- [ ] Все changelog-и: `updated`, oldest-first; `./mvnw` вместо `mvn`.

### 2. Исправить разрешение модулей

- [ ] `ModuleResolver.kt`: если `declaration.module == root.id`, обрабатывать
      self-import до filesystem-поиска; вернуть `CYCLIC_IMPORT` и для
      in-memory root.
- [ ] `ModuleResolver.kt`: ввести `name -> canonical` для обеих веток загрузки;
      при загрузке файла под новым именем фиксировать соответствие, чтобы
      последующий импорт того же имени в другом каталоге давал
      `DUPLICATE_MODULE_NAME`, независимо от порядка.
- [ ] `ModuleResolver.kt`: при выборе кандидата использовать
      `Files.isRegularFile`; каталог `*.luch` не должен блокировать fallback.
- [ ] `ModuleResolver.kt`: валидировать оставшиеся атрибуты `import` после
      `cfg`-фильтрации: `isr` → `INVALID_ATTRIBUTE_TARGET`, неизвестный →
      `UNKNOWN_ATTRIBUTE`, со span атрибута; не отбрасывать их молча.
- [ ] `Main.kt`: привести usage к фактическому обязательному `-o`; поведение не
      менять. Если решим делать `-o` необязательным — это отдельное изменение
      контракта, не в этом плане.

### 3. Закрыть тестовые пробелы

- [ ] `CfgTest`: positive filtering `static`/`const`/`struct`/`enum`; unknown
      `profile`/`target` → false без диагностики; `cfg`-removed `main` →
      `MISSING_MAIN`; multi-arg `cfg`, 2-arg `not`, top-level `Text`/`Path`;
      bad/duplicate `--profile`, `--llvm-bin` с `.ll`, firmware `host`.
- [ ] `CfgTest`: разделить проверку «оба platform-файла» (no duplicate,
      selected IR) и «только выбранный файл» (unselected nested file missing).
- [ ] `ModuleCheckerTest`: fallback-only import; `stdlib` из вложенного модуля;
      атрибуты импортов; `isr`/unknown на всех видах объявлений; self-import
      in-memory root; collision при обратном порядке alias/root.
- [ ] `AttributeFrontendTest`: `#[cfg]`, `#[cfg()]`, `#[cfg(any())]`, `Text`/
      `Identifier`, span аргументов, расширенная malformed-матрица; заменить
      unchecked cast на `assertInstanceOf`.

### 4. Проверка и коммиты

- [ ] `sh ./mvnw -q test -Dtest=CfgTest,ModuleCheckerTest,AttributeFrontendTest,CompilerTest,ModuleCliTest`.
- [ ] `sh ./mvnw -q clean test`.
- [ ] `sh ./mvnw -q -DskipTests package`.
- [ ] CLI-smoke: usage без `-o`; `#[foo] import data;`; self-import
      in-memory root; directory-shadow; nested root; diamond duplicate.
- [ ] `python3 agents-workflow/skills/spec-workflow/scripts/spec_index.py`;
      проверить ссылки; `specs/INDEX.md` не коммитить.
- [ ] `git diff --check`; `rg` по старым формулировкам; `git status` clean.
- [ ] Атомарные коммиты:
      1. `docs(specs): align cfg contracts with reviewed behavior`;
      2. `fix(compiler): harden module resolution edge cases` (+ changelog);
      3. `fix(cli): require -o in usage`;
      4. `test(compiler): close cfg review gaps` (+ verification docs).

## Acceptance criteria

- Ни один blocking/major пункт review не остаётся без исправления или явного
  решения с записанным rationale.
- `mvnw clean test` зелёный; targeted CLI-пробы проходят.
- В изменённых спецификациях нет утверждений, противоречащих коду; R-CFG-2
  достижим из R-CFG-1/EXT-CFG-1/README.
- Нет изменений в `docs/`; нет Doom-файлов; ветка не запушена, PR не создан.
- Каждый коммит содержит changelog затронутой спецификации; `specs/INDEX.md`
  пересобран локально и не закоммичен.

## Risks

- Изменение `name -> canonical` может изменить порядок диагностики в ромбах;
  покрыть обоими порядками импорта.
- Проверка атрибутов импортов может задеть `#[cfg]`; тестировать после
  фильтрации, не до неё.
- Правки спецификаций не должны превратиться в переписывание истории:
  менять только неверные утверждения и добавлять changelog.
- `-o` остаётся обязательным; если пользователь захочет default-output, это
  отдельная задача.
