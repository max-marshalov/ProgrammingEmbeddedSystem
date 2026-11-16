# Атомарные операции Cortex-M4: источники

- [ST PM0214](https://www.st.com/resource/en/programming_manual/dm00046982-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf):
  SRAM по умолчанию Normal memory; peripheral region — Device. Cortex-M4
  предоставляет LDREX/STREX и при неудачном STREX требуется повторить пару;
  исключение сбрасывает exclusive monitor. Это не доказательство атомарности
  относительно DMA/других мастеров. MPU может изменить тип памяти.
- [LLVM Atomic Instructions](https://llvm.org/docs/Atomics.html): atomic и
  volatile — независимые свойства; для ARM до v8 атомарные операции могут
  использовать LDREX/STREX и barriers. Реальный backend output и отсутствие
  внешних helper-функций нужно проверить на LLVM версии проекта.
- [LLVM LangRef: atomic ordering](https://llvm.org/docs/LangRef.html#atomic-memory-ordering-constraints):
  `seq_cst` задаёт порядок атомарных действий в модели LLVM. Для устройства и
  DMA нельзя автоматически переносить эту гарантию с SRAM.

Открыто: аппаратный опыт конкретного F427, взаимодействие с DMA, внешними
мастерами и необычными настройками MPU. R-ATOMIC-1 этого не обещает.
