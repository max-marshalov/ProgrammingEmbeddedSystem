# Отладка исходников Luch в QEMU

- **Date:** 2026-12-07
- **Command:** `sh mvnw -o -B -ntp -Dkotlin.compiler.daemon=false verify` и `python3 -B -m unittest discover -s tools/tests -v`
- **Environment:** WSL Ubuntu 22.04, OpenJDK 17, LLVM 23.1.6, QEMU 6.2.0, gdb-multiarch 12.1
- **Result:** 307 тестов JUnit и 9 тестов Python прошли, пропусков 0
- **Status:** passed

## Повторение

Из каталога `compiler/` в Linux / WSL с установленными инструментами:

```bash
export LUCH_LLVM_BIN=/usr/lib/llvm-23/bin
export LUCH_HOST_CLANG="$LUCH_LLVM_BIN/clang"
export LUCH_QEMU=/usr/bin/qemu-system-arm LUCH_GDB=/usr/bin/gdb-multiarch
export PATH="$LUCH_LLVM_BIN:$PATH"
sh mvnw -B -ntp -Dkotlin.compiler.daemon=false verify
LUCH_DEBUG_TEST_JAR=target/compiler-0.1.0-SNAPSHOT.jar python3 -B -m unittest discover -s tools/tests -v
```

```text
[INFO] Tests run: 307, Failures: 0, Errors: 0, Skipped: 0
Grammar: all checks passed
Scalar semantics: all checks passed
Checker: all checks passed
[INFO] BUILD SUCCESS
Ran 9 tests in 3.163s
OK
```

Семь тестов Python относятся к отладчику. Остальные два проверяют завершение существующего QEMU runner. [Набор проверок отладчика](../tools/tests/test_luch_debug.py)

## Результаты GDB

- В `calc.luch` пройдены `step`, `next` и `finish` между тремя кадрами. Проверены `arg = 3`, `signed_value = -4`, `fraction = 1.5`, оба значения `enabled`, изменения `static observed`, затенение `count` и обновление volatile-счётчика в SRAM с 0 до 1 за один шаг. [Сценарий GDB](../src/test/resources/debugger/session.gdb)
- Для составных типов GDB подтвердил смещения полей 0, 32 и 96 бит, значение `Ready = 17`, элемент массива 29 и длину среза 2. ARM-ссылка занимает четыре байта, срез восемь. [Проверки типов и области видимости](../src/test/resources/debug-types/values.gdb)
- На Windows адаптер Microsoft C/C++ 1.35.6 для VS Code подключился к QEMU в WSL через GDB 17.2. Через DAP получены подтверждение точки в `calc.luch:8`, стек и значения `enabled = true`, `count = 3`. После запроса `next` адаптер вернул строку 10 и `enabled = false`. [Конфигурация редактора](../../.vscode/launch.json)
- При запуске из готового Linux-пакета точка в Tetris сработала в `init_clock_counter` на `0x20000190`. Один `next` перевёл исполнение со строки 29 на 30. В стеке видны `init_clock_counter`, `main` на строке 105 и конечный кадр `Reset_Handler`. Тот же переход и значение `tetris_frames = 0` подтвердил адаптер VS Code на порту 3334. BIN занимает 8340 байт. `llvm-dwarfdump --verify` проверил восемь единиц компиляции и завершился сообщением `No errors.` [Исходник Tetris](../../examples/tetris/main.luch)
- Минимальный контроль локализовал исходную ошибку диапазонов на стадии `ld.lld --gc-sections`. После исправления релокаций контрольный release BIN сохранил размер 588 байт и SHA-256 `7f9de8a8deed0c07f590dbaa9ddc42978700a40587f5636111db04ab3570d32a`. [Исходный контроль](../../experiments/luch-gdb-lines/README.md)

Три сбоя старых проверок воспроизвелись и на исходной ревизии. При `-Os` компилятор мог удалить неиспользуемое статическое хранилище или предвычислить ошибочную ветвь. Тестовые программы теперь используют наблюдаемые обращения к памяти. Проверки размера, наличия символов и кодов ошибки проходят при обычной оптимизации.
