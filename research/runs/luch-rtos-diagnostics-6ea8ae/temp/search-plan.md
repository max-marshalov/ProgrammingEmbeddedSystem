| Вопрос | Где проверить | Контрпример |
|---|---|---|
| Снимок и live | OpenOCD thread_info, SEGGER RAM buffer | единственный поток встроенного QEMU |
| Предыстория | FreeRTOS trace hooks, Zephyr CTF и core dump | переполнение счётчика, утрата событий |
| Выбор диагностик | PI mutex в Linux, GDB stop API | ожидание с таймаутом и наследованием приоритета |
