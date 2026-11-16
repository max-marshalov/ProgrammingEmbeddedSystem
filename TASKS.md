# Task registry

<!-- Local tasks. Status: backlog | todo | in-progress | done | dropped -->
| ID | Title | Status | Links |
|---|---|---|---|
| T-42 | Тетрис на Луче для SDK-1.1M | done | [tasks/T-42.md](tasks/T-42.md), R-SDK-TETRIS-1 |
| T-41 | Исполняемый пакет компилятора | done | [tasks/T-41.md](tasks/T-41.md), R-COMPILER-APP-1 |
| T-40 | Программы и аудит control-builtins | done | [tasks/T-40.md](tasks/T-40.md), R-CONTROL-EXAMPLES-1 |
| T-39 | Барьеры, IRQ и аварийные builtins | done | [tasks/T-39.md](tasks/T-39.md), R-CONTROL-BUILTINS-1 |
| T-38 | Остаток языка и граф реализации | done | [tasks/T-38.md](tasks/T-38.md), [R-LANG-ROADMAP-1](specs/2026-11-12-language-roadmap.md) |
| T-37 | Modules and imports | in-progress | [tasks/T-37.md](tasks/T-37.md), [R-MODULE-1](specs/2026-11-12-modules.md) |
| T-36 | Runtime @addr_of | in-progress | [tasks/T-36.md](tasks/T-36.md), [R-ADDR-1](specs/2026-11-12-addr-of.md) |
| T-35 | References, slices and borrowing | in-progress | [tasks/T-35.md](tasks/T-35.md), [R-REF-1](specs/2026-11-11-references.md) |
| T-34 | Compile-time @size_of | in-progress | [tasks/T-34.md](tasks/T-34.md), [R-SIZEOF-1](specs/2026-11-11-size-of.md) |
| T-33 | Struct values | in-progress | [tasks/T-33.md](tasks/T-33.md), [R-STRUCT-1](specs/2026-11-11-structs.md) |
| T-32 | Fixed-size arrays | in-progress | [tasks/T-32.md](tasks/T-32.md), [R-ARRAY-1](specs/2026-11-11-fixed-arrays.md) |
| T-31 | Switch и поддержка enum | in-progress | [tasks/T-31.md](tasks/T-31.md), [R-SWITCH-1](specs/2026-11-11-switch.md) |
| T-30 | Глобальные скалярные const | in-progress | [tasks/T-30.md](tasks/T-30.md), [R-CONST-1](specs/2026-11-11-global-const.md) |
| T-29 | Цикл for от Parser до LLVM | done | [tasks/T-29.md](tasks/T-29.md), [R-FOR-1](specs/2026-11-11-for-loops.md) |
| T-28 | Атомарные операции и тесты Cortex-M4 | in-progress | [tasks/T-28.md](tasks/T-28.md), R-TEST-1, R-ATOMIC-1 |
| T-22 | Скалярные static и размещение в памяти | in-progress | [tasks/T-22.md](tasks/T-22.md), R-STATIC-1 |
| T-23 | Обработчики прерываний и тесты векторов | in-progress | [tasks/T-23.md](tasks/T-23.md), R-TEST-1, T-6 |
| T-24 | Переполнение стека и безопасная глубина | backlog | [tasks/T-24.md](tasks/T-24.md), R-TEST-1 |
| T-25 | Завершить аппаратную матрицу периферии | in-progress | [tasks/T-25.md](tasks/T-25.md), R-TEST-1, T-23 |
| T-26 | Согласовать расхождения ТЗ и языка | in-progress | [tasks/T-26.md](tasks/T-26.md), R-TEST-1, R-FLOAT-1 |
| T-27 | Тип float и проверки Cortex-M4F | in-progress | [tasks/T-27.md](tasks/T-27.md), R-FLOAT-1 |
| T-21 | Тесты компилятора и периферии STM32F427 | in-progress | [tasks/T-21.md](tasks/T-21.md), R-TEST-1 |
| T-20 | Минимальный доступ к периферии STM32F427 | in-progress | [tasks/T-20.md](tasks/T-20.md), R-PERIPHERAL-1 |
| T-19 | Первый образ прошивки компилятора | in-progress | [tasks/T-19.md](tasks/T-19.md), R-FIRMWARE-1 |
| T-18 | Начальный слой языка | in-progress | [tasks/T-18.md](tasks/T-18.md), R-LANG-BASE-1 |
| T-1 | Terminate the trace from the fault handler | todo | [tasks/T-1.md](tasks/T-1.md), [ADR-0003](adrs/0003-terminate-the-trace-on-every-path.md), R-RUNTIME-1 |
| T-2 | Confirm DWARF debugging on the stand | done | [tasks/T-2.md](tasks/T-2.md), R-RUNTIME-1, R-RUNTIME-2 |
| T-3 | Promote the prototype runtime core | todo | [tasks/T-3.md](tasks/T-3.md), R-RUNTIME-1 |
| T-4 | Close the open items in the contract record | todo | [tasks/T-4.md](tasks/T-4.md), R-RUNTIME-1 |
| T-5 | Promote the F427 standalone `flash` profile | todo | [tasks/T-5.md](tasks/T-5.md), R-RUNTIME-2, ADR-0004, ADR-0006 |
| T-6 | Add the F427 IRQ enum, vector table and F407 split | todo | [tasks/T-6.md](tasks/T-6.md), R-RUNTIME-2, ADR-0006 |
| T-7 | Decide and implement the `print` ABI | backlog | [tasks/T-7.md](tasks/T-7.md), R-RUNTIME-2 |
| T-8 | Verify DWARF for compiler-emitted images | todo | [tasks/T-8.md](tasks/T-8.md), R-RUNTIME-2 |
| T-9 | Verify BKPT escalation without a debugger | done | [tasks/T-9.md](tasks/T-9.md), R-RUNTIME-2 |
| T-10 | Verify the physical button and debounce | done | [tasks/T-10.md](tasks/T-10.md), R-RUNTIME-2 |
| T-11 | Bring up I2C1 and the SSD1306 OLED | done | [tasks/T-11.md](tasks/T-11.md), R-RUNTIME-2 |
| T-12 | Map the keypad, RTC and IMU on I2C1 | done | [tasks/T-12.md](tasks/T-12.md), R-RUNTIME-2 |
| T-13 | Make flash programming repeatable on the stand | backlog | [tasks/T-13.md](tasks/T-13.md), R-RUNTIME-2 |
| T-14 | Verify `@critical` codegen and effects | in-progress | [tasks/T-14.md](tasks/T-14.md), R-CRITICAL-1, R-RUNTIME-2 |
| T-15 | Characterize the remaining I2C1 details | done | [tasks/T-15.md](tasks/T-15.md), R-RUNTIME-2 |
| T-16 | Replace or reference-test the LSM9DS1 accelerometer | backlog | [tasks/T-16.md](tasks/T-16.md), R-RUNTIME-2 |
| T-17 | Manually regress the restored sdk11m-probe tree | backlog | [tasks/T-17.md](tasks/T-17.md), [MANUAL_RUN.md](experiments/sdk11m-probe/MANUAL_RUN.md), R-RUNTIME-2 |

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
