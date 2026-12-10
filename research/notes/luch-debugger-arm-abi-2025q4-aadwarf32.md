---
title: Luch debugger - Arm ABI 2025Q4, AADWARF32
id: luch-debugger-arm-abi-2025q4-aadwarf32
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:12.387037Z'
source: https://github.com/ARM-software/abi-aa/blob/2025Q4/aadwarf32/aadwarf32.rst
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

От производителя перемещаемых объектов требуется `.debug_frame` для раскрутки стека отладчиком. CFA указывает значение SP в месте вызова в предыдущем кадре. Проверить покрытие обычных функций в итоговом ELF и три кадра в GDB. Для перехода через обработчик исключения требуется отдельная аппаратная проверка.