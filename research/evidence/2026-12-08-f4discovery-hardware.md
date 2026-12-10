# STM32F4Discovery: физическая проверка Luch debugger, 2026-12-08

## Оборудование и сохранение

- Внешний ST-Link: V2J46M31, target 3,21–3,22 В.
- MCU: `Device ID 0x413`, Rev Z, STM32F405xx/F407xx/F415xx/F417xx, flash 1 МБ.
- Полный backup: `hardware-backups/f4discovery-before-luch-debug-20261208.bin`.
- SHA-256: `24fed1c867af676fc0f0462a34ebb332f18ca20336d33d458940c18c11f73d0e`.

## Запись

`STM32_Programmer_CLI -c port=SWD -w build/f4discovery-debugger.bin 0x08000000 -v -rst`
записал 1140 байт в сектор 0 и сообщил `Download verified successfully`.

## GDB на железе

Нативный OpenOCD 0.12 из STM32CubeIDE 1.18.0 использовал официальные скрипты
OpenOCD и `openocd.cfg`. `verify-openocd-attached.gdb` без `load` и Under Reset:
все три load-секции `matched`; breakpoints, step, next, finish, backtrace до
`Reset_Handler`, args/locals/static и `leds = 0x1000` — PASS.

`session.gdb` остановился на `main.luch:46`: `value=0`, `count=0`,
`fraction=1.5`, `enabled=true`, `signed_value=-4`; стек
`debug_sample → main → Reset_Handler` — PASS.

`verify-openocd-runtime.gdb`: первая итерация `debug_ticks=1`, `leds=0x1000`,
вторая `debug_ticks=2`, `debug_value=3`, `counter=1`, `leds=0x2000`.
GPIOD ODR после записи: `0x1000`, затем `0x2000`. После удаления breakpoints и
`monitor resume` ODR через секунду отличался — free-run PASS.

## Неудачный альтернативный путь

ST-LINK GDB server 7.10.0 при GDB `load` вызывал CubeProgrammer с
`Connect mode: Under Reset`. Образ записывался и verify проходил, затем server
дважды терял target (`Target unknown error 19` / `Target no device found`).
Обычный CubeProgrammer восстанавливался только после физического переподключения
USB probe и CN1. Этот путь удалён из инструкции; используется OpenOCD без
повторной записи и без Under Reset.

## Границы

Проверены регистры GPIOD и свободный ход MCU; визуальное наблюдение цвета LED
пользователем в этот протокол не входит. Полный backup не изменялся.
