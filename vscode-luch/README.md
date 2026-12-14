# vscode-luch — языковая поддержка для `luch`

Расширение для VS Code для языка программирования **luch** — встраиваемого языка для STM32F427 (Cortex-M4), без HAL и libc, с компиляцией в LLVM IR и прошивку (.bin/.elf).

## Что входит

| Компонент | Назначение |
|---|---|
| Подсветка синтаксиса | TextMate-грамматика (`syntaxes/luch.tmLanguage.json`) для `.luch` файлов |
| Конфигурация языка | `language-configuration.json` (комментарии, скобки, автозакрытие, отступы) |
| языковой сервер (LSP) | `client/server.js` — запускает компилятор `luch` и отображает ошибки в Problems |
| Команды сборки | `client/extension.js` — сборка LLVM IR и прошивки из терминала VS Code |

## Установка

### Из исходников (разработка)

1. Убедитесь, что компилятор luch собран:

```bash
cd compiler
./mvnw package
```

Это создаст `compiler/target/compiler-0.1.0-SNAPSHOT.jar`.

2. Установите зависимости расширения:

```bash
cd vscode-luch
npm install
```

3. Откройте папку `vscode-luch` в VS Code и нажмите `F5` — откроется новое окно VS Code с расширением в режиме разработки.

### Установка параметров

В настройках VS Code (`File → Preferences → Settings`, раздел "Luch") укажите:

| Параметр | По умолчанию | Описание |
|---|---|---|
| `luch.compilerJar` | (поиск автоматически) | Путь к `compiler-0.1.0-SNAPSHOT.jar` |
| `luch.llvmBin` | (пусто) | Директория с инструментами LLVM |
| `luch.runtimeDir` | (пусто) | Директория runtime компилятора |
| `luch.profile` | `flash` | Профиль прошивки: `flash` или `qemu` |
| `luch.diagnosticEnabled` | `true` | Показ ошибок в Problems; выключение немедленно убирает диагностики, включение перепроверяет открытые файлы |

## Команды

| Команда | Назначение |
|---|---|
| `Luch: Build LLVM IR (.ll)` | Скомпилировать открытый `.luch` файл в LLVM IR |
| `Luch: Build Firmware (.bin)` | Собрать прошивку для STM32F427 (рядом с `.bin` компилятор сам пишет `.elf`) |
| `Luch: Check Current File` | Вручную проверить текущий файл компилятором |
| `Luch: Show Output Log` | Открыть канал вывода Luch |

Команды доступны через Command Palette (`Ctrl+Shift+P` / `Cmd+Shift+P`).

Если `java` недоступна в `PATH`, сервер один раз за сессию показывает ошибку
запуска компилятора и дублирует её в Output channel `Luch` (команда
`Luch: Show Output Log`); повторные проверки сообщение не повторяют.

### Ограничение диалога сохранения (Linux/Electron)

В VS Code 1.138.0 (Electron 42, Linux) нативный диалог сохранения с фильтром
`LLVM IR` (`.ll`) или `Firmware binary` (`.bin`) добавляет расширение к имени:
принятие предложенного `main.ll` даёт `main.ll.ll`, `main.bin` —
`main.bin.bin`. Если ввести в поле имени имя без расширения (`main`), диалог
вернёт `main.ll` / `main.bin`. Ограничение воспроизводится прямым вызовом
Electron `dialog.showSaveDialog` с `filters` и не связано с логикой
расширения; подробности — в
`specs/2026-12-08-vscode-luch-behavior.md`. Чтобы получить обычное имя,
введите имя без расширения или переименуйте файл после сохранения.

## Тестирование

Запустить проверку интеграции с компилятором:

```bash
npm test
# или напрямую:
node ./test/run_tests.js
```

Тесты проверяют:
- Парсер диагностик (unit) и правила грамматики (unit)
- LSP-сценарии без VS Code: handshake, импорты несохранённого документа, severity Error
- Успешную компиляцию валидного `main.luch` в LLVM IR
- Обнаружение синтаксических ошибок (код `SYNTAX_ERROR`)

## Архитектура языка `luch`

Краткий обзор синтаксиса (подробнее в [документации репозитория](../docs/language_spec.md)):

```luch
fn main() {
    let n: i32 = 0;
    while n < 10 {
        n = n + 1;
    }
    return;
}
```

- `fn` / `let` / `static` / `const` / `import` — объявления
- `if` / `else` / `while` / `for` / `return` / `break` / `continue` — управление
- `switch ... =>` с `_` (wildcard) — множественный выбор
- `@critical` — критическая секция
- Типы: `i8/i16/i32`, `u8/u16/u32`, `bool`, `float`, `str`, `void`, `ref`/`mref`, `atomic_u32`
- Builtin-функции с префиксом `@`: `@read_volatile_u8`, `@write_volatile_u8`, `@dmb`, `@len`
- Атрибут `@[isr(...)]` для обработчиков прерываний

## Требования

- VS Code ^1.85.0
- Java 17+ (для запуска компилятора luch)
- Собранный JAR компилятора (`compiler/target/compiler-0.1.0-SNAPSHOT.jar`)

## Лицензия

MIT
