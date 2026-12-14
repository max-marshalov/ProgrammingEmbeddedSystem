# T-20261214-vscode-luch-debug-verification — проверка плагина vscode-luch-debug

Status: done (локальная задача; ветка `test/vscode-luch-debug-verification` от `main`).
Spec: [R-VSCODE-DEBUG-1](../specs/2026-12-08-vscode-debugger.md).

Why: живое тестирование `vscode-luch-debug` было отложено при исправлении
базового `vscode-luch` (T-20261214-vscode-luch-defects). Изолированный запуск
VS Code под Xvfb уже подтвердил базовый сценарий отладки в QEMU, но пакет
нужно проверить полностью: unit-тесты клиента, DAP-сценарии с QEMU, отказы
протокола и политик, Extension Host, сборка и установка VSIX, а также
ограничения, требующие физической платы. Проверка не должна перехватывать
окно и фокус рабочего рабочего стола.

## Scope

Входит:

- `vscode-luch-debug/test/` — запуск существующих Node/Python/Extension Host
  проверок и фиксация результатов;
- `vscode-luch-debug/adapter/` — сборка Kotlin-адаптера и проверка DAP с
  настоящим QEMU/GDB;
- `vscode-luch-debug/package.json` и клиент — проверка конфигураций, команд,
  меню, views и предупреждений валидации расширения в VS Code;
- упаковка VSIX и проверка его установки в изолированном профиле VS Code;
- фиксация найденных дефектов отдельными задачами/исправлениями без
  смешивания с этой проверкой.

Не входит:

- базовое расширение `vscode-luch` и его LSP (выполнено в
  T-20261214-vscode-luch-defects / PR #27);
- физическая плата STM32F407VG, F4 Discovery и STM32F427 SDK-1.1M:
  ST-Link, OpenOCD-сессия, SWO/RTT и running-read SRAM на железе — для них
  доступна только офлайн-проверка конфигураций и имитаторов без платы;
- изменения `compiler/`, `docs/` и `vscode-luch/`.

## Предусловия и изоляция

Инструменты: `Xvfb` (`xorg-server-xvfb`), `qemu-system-arm`, ARM-совместимый
GDB (`gdb` 18.1; для preflight нужен `gdb-multiarch` — временный symlink в
`/tmp/vsc-debug/bin`), Java 25, LLVM 23.1.7 (`clang`, `ld.lld`,
`llvm-objcopy` в `/usr/bin`), Node/npm, Python 3, собранный
`compiler/target/compiler-0.1.0-SNAPSHOT.jar`.

Подготовка:

- `bash compiler/mvnw -B -ntp -f vscode-luch-debug/adapter/pom.xml package -DskipTests`
  → `vscode-luch-debug/adapter/target/luch-debug-adapter.jar`;
- `cd vscode-luch-debug && npm ci --ignore-scripts`;
- фикстуры:
  - `live-fixture.elf/.bin` в `vscode-luch-debug/adapter/target/` для
    `extension_host.js`, `qemu_session.py`, `offline.py`;
  - `compiler/target/luch-live-demo.elf/.bin` для `managed_host.js`;
  - сборка компилятором с `--profile qemu -g --runtime compiler/runtime
    --llvm-bin /usr/bin`.

Запуск VS Code без окна на рабочем столе: `xvfb-run -a`, **обязательно**
`env -u WAYLAND_DISPLAY XDG_SESSION_TYPE=x11` и запуск
`/usr/lib/electron42/electron /usr/lib/code/code.mjs --ozone-platform=x11`
с отдельными `--user-data-dir` и `--extensions-dir`. Простой `code` под
`xvfb-run` без этого открывает окно в Wayland, потому что Electron 42
предпочитает `WAYLAND_DISPLAY` и игнорирует `DISPLAY`.

## Предварительно подтверждено (2026-12-14)

- `extension_host.js`: PASS — внешний QEMU, `attach`, остановка на
  `main.luch:7`, `local = 1`; результат
  `vscode-luch-debug/.test-host/host-result.json`.
- `managed_host.js`: PASS — managed QEMU, вход в `main`, `local = 1`,
  `sample.values[1] = 29`, две выборки `counter: 25390 → 144074`,
  breakpoint в цикле на строке 13, QMP работает; результат
  `vscode-luch-debug/.test-host/managed-linux-result.json`.
- Предупреждение VS Code при загрузке расширения:
  `Menu item references a command debug.action.openDisassemblyView which is
  not defined in the 'commands' section.` (`vscode-luch-debug/package.json:636`);
  требуется отдельно выяснить, ломает ли это кнопку меню.

## План проверки

### Автоматические проверки

- [x] `cd vscode-luch-debug && npm test` — 12/12 pass, 0 fail:
      `profiles.test.js`, `history.test.js`, `preflight.test.js`,
      `trace.test.js` (включая JSONC, неизвестные поля, комментарии,
      вложенные массивы и trailing commas).
- [x] `PATH=/tmp/vsc-debug/bin:$PATH LUCH_LLVM_BIN=/usr/bin LUCH_GDB=/usr/bin/gdb
      python3 vscode-luch-debug/test/qemu_session.py` — 6/6 OK за 5.5 с:
      attach/debug/live, шаги, потеря цели, запрет flash при attach, бюджет
      запросов, потеря Tcl-канала; проверены QMP, RUNNING-выборки,
      `readRunning` (включая отказ вне SRAM) и `readMemory` на границе SRAM.
- [x] `python3 vscode-luch-debug/test/offline.py` — 20/20 OK за 19.1 с:
      Tcl allowlist/фрагменты/EOF/запрещённые адреса, OpenOCD policy,
      attach без `*stopped`, flash/verify/reset, owned/занятый сервер,
      running SRAM Tcl, faults, замена точек, trace, бюджеты, SVD/W1C.
- [x] Короткий `endurance.py --cycles 3 --seconds 5`: 3/3 cycles clean,
      25 выборок за 5.088 с, median interval 202.98 мс, max 208.53 мс,
      peak RSS 79 272 КиБ; дочерних процессов после прогона нет.
- [x] `npx --yes --package=@vscode/vsce@3.6.2 -- vsce package --skip-license
      -o /tmp/vsc-debug/vscode-luch-debug.vsix` — 46 файлов, 2.34 МБ,
      внутри `adapter/target/luch-debug-adapter.jar` и
      `node_modules/jsonc-parser/`; установка в
      `/tmp/vsc-debug-vsix/ext` дала
      `luch-lang.vscode-luch-debug@0.1.9`; Extension Host из установленного
      VSIX прошёл `extension_host.js` PASS, `extensionPath` указывал на
      установленную папку VSIX.

### Extension Host в изолированном Xvfb

- [x] Повтор `extension_host.js` и `managed_host.js` на чистых профилях
      Xvfb: оба PASS; `host-result.json` (`main.luch:7`, `local=1`) и
      `managed-linux-result.json` (`entry=main`, `local=1`,
      `counter 14378 → 124668`, `runningBreakpointLine=13`, `qmp=true`);
      предупреждение о `debug.action.openDisassemblyView` воспроизведено.
- [x] Предупреждение `debug.action.openDisassemblyView` — это warning
      валидации `package.json`, а не функциональная ошибка: встроенная
      команда `debug.action.openDisassemblyView` есть в реестре VS Code
      1.138.0 (`getCommands(true)` → `hasOpenDisassemblyView: true`,
      всего 2797 команд), контекстный ключ `luch.debug.state` выставляется
      в `client/extension.js:28-31`, а вызов команды в HALTED-состоянии
      через установленный VSIX вернул `ok: true`; других сообщений с
      префиксом `[luch-lang.vscode-luch-debug]` в renderer-логе нет.
      Отдельно отмечено как неблокирующее замечание к валидации.
- [x] Запуск изолирован: использован `xvfb-run` + прямой Electron
      `--ozone-platform=x11` с `env -u WAYLAND_DISPLAY XDG_SESSION_TYPE=x11`
      и отдельными `--user-data-dir`/`--extensions-dir`; окно на рабочем
      столе не создавалось; после прогонов `electron`, `qemu-system-arm`,
      `Xvfb` и Kotlin daemon отсутствуют.
- [x] Дополнительный Extension Host-тест из установленного VSIX:
      переключение с `luch.live` на `luch.registers` отправило
      `luch.live.unsubscribe` (1), закрытие сайдбара — ещё один
      unsubscribe (2); открытие disassembly view отправило `disassemble`;
      `debug.action.openDisassemblyView` выполнилась без ошибки.

### Покрытие требований R-VSCODE-DEBUG-1

- [x] Attach без записи и flash, managed launch, замена точек по файлу,
      шаги, кадры, значения и отключение проверены
      `extension_host.js`, `managed_host.js`, `qemu_session.py` и
      `offline.py`; отказ flash на attach и замена точек — отдельными
      тестами `offline.py`.
- [x] Ошибка сборки/подключения обрывает запуск (тесты release/owned
      server, busy port, OpenOCD timeout/failure, failed download/verify
      в `offline.py`); `launch.json` сохраняет неизвестные поля,
      переменные и комментарии JSONC (`profiles.test.js`).
- [x] Для QEMU статические данные читаются из SRAM 128 КиБ через
      QMP/`readRunning` и ограничения диапазона (`qemu_session.py`,
      `Adapter.kt`/`Inspection.kt`/`Memory`); смена значений в RUNNING
      подтверждена; запрет локальных/побочных эффектов и границы
      зафиксированы в `Inspection.kt` и тестах `offline.py`; остановка
      опроса при скрытии/закрытии панели подтверждена дополнительным
      Extension Host-тестом (`luch.live.unsubscribe`).
- [x] SDK-1.1M: собран `compiler/target/sdk1-debug.elf`; preflight профиля
      `Luch · SDK-1.1M (FT2232 JTAG)` прошёл без USB
      (`ARM ELF`, Java 25, GDB 18.1, OpenOCD 0.12.0); разбор
      `experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg`
      через `openocd -c 'echo targets=[target names]; shutdown'` вывел
      `targets=stm32f427vit6.cpu` и завершился с кодом 0 без платы.
- [x] Ограничения зафиксированы: физическая плата STM32F407VG/F4
      Discovery, ST-Link, живой OpenOCD-сеанс, SWO/RTT, running-read
      через SWD/GPIO и проверка FT2232 в железе не выполнялись и
      остаются непроверенными; офлайн/preflight результаты не являются
      аппаратной приёмкой. Полный многочасовой soak не запускался.

## Результаты проверки (2026-12-14)

- Основной прогон и Extension Host выполнялись под изолированным Xvfb;
  тестовые артефакты (`/tmp/vsc-debug`, `/tmp/vsc-debug-vsix`,
  `/tmp/vsc-debug-verify`, `compiler/target/*`, `vscode-luch-debug/adapter/target/*`,
  `.test-host/`) остались вне коммита.
- Функциональных дефектов отладчика, блокирующих сценарий QEMU, не
  найдено. Единственное наблюдение — warning валидации
  `debug.action.openDisassemblyView` из `package.json:636`; команда и
  пункт меню работают, warning не ломает запуск.
- Для повторного теста установленного VSIX использовались
  `--extensionDevelopmentPath` с распакованной установленной копией в
  `/tmp/vsc-debug-vsix/ext/luch-lang.vscode-luch-debug-0.1.9`, так как
  `--extensionTestsPath` без `--extensionDevelopmentPath` не запускает
  Extension Host-тесты (окно открывается, но тест не стартует).

## DoD

- [x] Все автоматические проверки и Extension Host-сценарии, выполнимые без
      платы, пройдены или зафиксированы как дефекты с воспроизведением.
- [x] Проверка выполнена в изолированном Xvfb-профиле без окна и перехвата
      фокуса; после прогонов нет оставшихся процессов.
- [x] Найденные дефекты оформлены отдельно (с файлом, строкой и шагами
      воспроизведения), исправления не смешаны с планом проверки; warning
      `debug.action.openDisassemblyView` зафиксирован как неблокирующее
      замечание, отдельный функциональный дефект не обнаружен.
- [x] Результаты, команды, артефакты и аппаратные ограничения записаны в
      этой задаче; временные артефакты (`node_modules`, `target`,
      `.test-host`) не коммитятся.
- [x] Если поведение изменено — обновлены соответствующий spec-changelog,
      README/CHANGELOG и локальные индексы; поведение не менялось,
      отражена только проверка.
