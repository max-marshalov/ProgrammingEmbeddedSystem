# Проверка компилятора и образов Cortex-M4

Дата исследования: 2026-11-10. Контекст: тесты существующего целочисленного
подмножества Luch и образов STM32; `docs/language_spec.md` и
`docs/requirements.md` остаются источником языкового контракта.

## Карточки источников

- **T1 — LLVM Language Reference**, https://llvm.org/docs/LangRef.html:
  целочисленные `add`/`mul` без флагов переполнения вычисляются по модулю
  ширины; `nsw`/`nuw` позволяют получить poison. Деление на ноль и signed
  `MIN / -1` в LLVM являются неопределённым поведением. Следствие: тестировать
  значения на границах и отдельно контролируемую обработку исключительных
  делений; аппаратная инструкция без проверки недостаточна.
- **T1 — LLVM Undefined Behavior Manual**, https://llvm.org/docs/UndefinedBehavior.html:
  неопределённое поведение может менять допустимые оптимизации; потому
  дополнительно полезен запуск IR с разными уровнями оптимизации.
- **T1 — LLVM llvm-readobj**, https://llvm.org/docs/CommandGuide/llvm-readobj.html:
  `--symbols` показывает таблицу символов ELF. Вместе со сравнением размера
  непосредственно BIN это позволяет проверять сохранение достижимой функции и
  удаление недостижимой, не измеряя размер отладочных разделов ELF.
- **T1 — Arm, Cortex-M4 FPU**, https://developer.arm.com/community/arm-community-blogs/b/architectures-and-processors-blog/posts/10-useful-tips-to-using-the-floating-point-unit-on-the-arm-cortex--m4-processor:
  FPU Cortex-M4 исполняет операции одинарной, но не двойной точности. Сам факт
  наличия FPU не означает поддержку `double` аппаратными инструкциями.
  Документ Arm о вариантах Cortex-M подтверждает это:
  https://developer.arm.com/community/arm-community-blogs/b/architectures-and-processors-blog/posts/armv6-m-vs-armv7-m---unpacking-the-microcontrollers.

## Границы вывода

На момент исследования язык ещё не содержал float и скалярных static. Позднее
пользователь разрешил расширение только `float` (R-FLOAT-1), а scalar static
описан в R-STATIC-1; фактический статус проверок ведётся в `compiler/TEST_MATRIX.md`.
Динамическая память и `double` в текущий объём не входят. Неглубокая рекурсия
в эмуляторе не доказывает обнаружение переполнения стека или работу на STM32F427.
