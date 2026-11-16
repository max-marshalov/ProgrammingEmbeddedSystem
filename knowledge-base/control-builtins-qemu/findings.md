# Cortex-M control-builtins: проверка

- ARM описывает PRIMASK и инструкции маскирования прерываний; для вложенности проверяем фактическое старое состояние, включая вход при уже установленной маске. Источник: [ARM](https://developer.arm.com/community/arm-community-blogs/b/embedded-and-microcontrollers-blog/posts/cutting-through-the-confusion-with-arm-cortex-m-interrupt-priorities).
- LLVM использует `sideeffect` и `~{memory}` для описания побочных эффектов встроенного ассемблера. Проверка оптимизированного IR дополняет, но не заменяет проверку Cortex-M. Источник: [LLVM](https://llvm.org/docs/LangRef.html#inline-assembler-expressions).
- QEMU `netduinoplus2` является моделью STM32; CPU/SRAM-проверки не подтверждают взаимодействие с физическими внешними устройствами. Источник: [QEMU](https://www.qemu.org/docs/master/system/arm/stm32.html).
