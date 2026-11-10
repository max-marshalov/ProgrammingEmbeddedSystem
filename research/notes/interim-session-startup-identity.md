---
title: "Сеанс, startup и идентичность target: committed position"
id: interim-session-startup-identity
tags: [luch-gdb-integration-b64a7f, locus-session-startup-identity]
created: 2026-10-29T00:00:00Z
type: interim
status: review
---

# Сеанс, startup и идентичность target

Locus score29; additional-source cap10, использован1. Прочитаны карточки и заново открыты значимые разделы MI output/async, OpenOCD events, QEMU loader, GDB memory и process APIs. Новый источник [[hpr-depth-runtime-01]] — ST PM0214 Rev10. Детальные результаты: [запуск и targets](../gdb-integration/04-launch-attach-and-targets.md), [состояние runner](../gdb-integration/05-gdb-state-and-runner.md). Исследование не исполняло firmware или target-сессию.

## Установленные механизмы

- MI results коррелируются token, async events — изменениями состояния; token у stop обычно отсутствует. Это требует отдельной execution-generation модели tooling, а не нового предположения о протоколе. [MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html).
- Открытие ELF не устанавливает firmware identity. Проверять readonly code ranges до software breakpoints и связывать их с source hashes; невозможность readback означает unverified D17. [GDB Memory](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Memory.html).
- OpenOCD attach требует server-hook audit; flash/RAM/reset contract различается. Generic loader PC не равен полной инициализации Cortex-M. [OpenOCD events](https://openocd.org/doc/html/CPU-Configuration.html), [QEMU loader](https://www.qemu.org/docs/master/system/generic-loader.html), [[hpr-depth-runtime-01]].
- QEMU -S документирован; старый локальный сбой не воспроизведён и не должен определять универсальный workaround. F405 model, partial RCC и cLab completion дают разные границы приёмки. [QEMU GDB](https://www.qemu.org/docs/master/system/gdb.html), [STM32 models](https://www.qemu.org/docs/master/system/arm/stm32.html).

## Предлагаемые изменения R-DEBUG-1

Уточнить раздел11: session/inferior/thread/execution generation, stop без token, заранее созданный pendingAction, invalidation frames/values после resume. В разделах10/13 закрепить профильные SP/PC/VTOR/startup invariants, identity перед breakpoint insertion, server config audit для attach и ownership-aware cleanup. Добавить D19 transcript cases и D20 process-tree failure cases. Это не расширяет P0/P1 до RTOS или полноценного IDE adapter.

## Committed position

Выбран один проверяемый trust chain: **source/build identity → profile-valid target startup → readonly target comparison → current session execution generation → validated stop/frame → value assertion**. Каждый недоказанный переход сохраняется как явное ограничение. Нельзя компенсировать неверный boot правильным DWARF, неизвестную firmware — manifest хоста, а неверное ожидание stop — sleep или exit0. Уверенность высокая для документированных механизмов, средняя для предложенной архитектуры и низкая для непройденной конкретной аппаратной конфигурации. Позицию изменят воспроизводимый тест выбранной версии target/toolchain, демонстрирующий иной поддержанный способ startup/identity, либо подтверждённое ограничение GDB/server, из-за которого предложенная последовательность недоступна; тогда нужен профильный вариант с честной пониженной гарантией, не ложный PASS.
