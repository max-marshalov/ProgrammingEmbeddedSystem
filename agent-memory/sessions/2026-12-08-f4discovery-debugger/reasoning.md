# Reasoning

## Main Decisions
Локальный runtime дешевле и безопаснее изменения компилятора. Прямая LLVM-линковка обходит только несовместимую F427-валидацию, сохраняя штатный frontend и DWARF.

## Tradeoffs
Дополнительный build script вместо обычного `--runtime`; зато память и векторы F407 явны и проверяемы.

## Risks
CN2 предназначен для обратного сценария, поэтому инструкция использует P1/P2. 3V — reference, питание отдельное. QEMU не подтверждает GPIO/probe.

## Notes For Future Agent Runs
Для общего F407 target нужно изменить `FirmwareBuilder.validateImage`, profile cfg и векторы; этот пример сознательно не расширяет compiler API.
