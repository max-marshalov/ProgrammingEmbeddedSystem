# Источники для тестов control-builtins

- [Arm Cortex-M interrupt priorities](https://developer.arm.com/community/arm-community-blogs/b/embedded-and-microcontrollers-blog/posts/cutting-through-the-confusion-with-arm-cortex-m-interrupt-priorities): PRIMASK и CPSID/CPSIE. Сценарии: вложенное сохранение/восстановление и pending IRQ; приоритеты не проверяются по одному только состоянию PRIMASK.
- [LLVM Language Reference: inline assembler](https://llvm.org/docs/LangRef.html#inline-assembler-expressions): sideeffect и `~{memory}` описывают эффекты inline asm оптимизатору. Сценарий: сохранение обращений к памяти при O2; аппаратное упорядочивание DMA требует отдельной модели.
- [QEMU STM32 boards](https://www.qemu.org/docs/master/system/arm/stm32.html): `netduinoplus2` — модель STM32; результаты конкретной версии и физический F427 нельзя считать взаимозаменяемыми. Подтверждать только наблюдаемые CPU/SRAM результаты.
- Локальное подтверждение: `knowledge-base/sdk11m-f427-stand.md` и `research/2026-11-10-volatile-critical-evidence.md`; предшествующие аппаратные наблюдения относятся к прежним тестам и не доказывают новую реализацию.
