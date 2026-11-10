# Cortex-M4 ISR и карта векторов STM32F4

Проверено 2026-11-10 по документации производителя; исполнение языкового ISR
пока не проверено. Полное исследование — `research/notes/2026-11-10-isr-design.md`.

- Значение внешнего CMSIS IRQn не является индексом таблицы: после 16 системных
  позиций добавляется IRQn. [ST F427](https://raw.githubusercontent.com/STMicroelectronics/cmsis-device-f4/master/Include/stm32f427xx.h),
  [ST F405](https://raw.githubusercontent.com/STMicroelectronics/cmsis-device-f4/master/Include/stm32f405xx.h).
- Последний внешний IRQ F427 равен 90, F405 — 81; reserved-слоты различаются.
  [ST startup F427](https://raw.githubusercontent.com/STMicroelectronics/cmsis-device-f4/master/Source/Templates/gcc/startup_stm32f427xx.s),
  [ST startup F405](https://raw.githubusercontent.com/STMicroelectronics/cmsis-device-f4/master/Source/Templates/gcc/startup_stm32f405xx.s).
- [ST PM0214](https://www.st.com/resource/en/programming_manual/dm00046982-stm32-cortex-m4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf):
  на исключении аппаратно сохраняется базовый кадр, LR получает EXC_RETURN;
  возврат возможен через BX или загрузку PC, включая POP/LDM/LDR. Точная
  последовательность зависит от ABI, стека и контекста FPU.
- [Arm AAPCS32](https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst):
  вызываемая функция сохраняет callee-saved регистры и SP, публичная граница
  требует 8-байтного выравнивания стека.
