---
title: Luch RTOS fault evidence scope
id: luch-rtos-fault-evidence-scope
tags:
- luch-rtos-gaps-92d957
created: '2026-12-08T09:00:12.199745Z'
source: https://docs.zephyrproject.org/latest/services/debugging/coredump.html
status: draft
type: source-analysis
deprecated: false
---

Zephyr позволяет сохранять регистры и стек аварийной задачи. В текущем общем обработчике Луча записываются HFSR и состояние выполнения. Минимальный диагностический формат должен учитывать достоверность стекового кадра.

Для порта ОСРВ STM32 PM0214 задаёт расположение PC и xPSR в первых восьми словах как базового, так и расширенного FP-кадра. При ошибках стекирования содержимое кадра может быть частичным. Проверка MPU в QEMU дала CFSR.MSTKERR и завершённую запись с `frame_valid = 0`. На физической Discovery эскалация UDF дала HFSR.FORCED, CFSR.UNDEFINSTR и точное совпадение сохранённого PC с тестовой инструкцией. [PM0214](https://www.st.com/resource/en/programming_manual/DM00046982-.pdf) · [Воспроизводимый тест](../../examples/luch-rtos/tests/fault.sh)
