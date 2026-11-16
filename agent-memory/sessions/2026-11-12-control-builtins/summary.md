# Шесть builtins

- Изучены код, память и контракты; спецификация T-39 записана до реализации.
- Исходные 5 тестов ожидаемо упали; после реализации 36 focused-тестов прошли без ошибок/пропусков: Checker, Borrow/For/Critical, host O0/O2, ARM O0/O2, QEMU и flash ELF/BIN.
- Доработан эффект безопасного helper: неизменённый локальный save-state и его копии не считаются разрешением IRQ при masked-входе. Mutable/raw aliases и reassign консервативно инвалидируют доказательство.
- Полный clean verify: 256 passed, 0 failures/errors/skips, BUILD SUCCESS; JAR собран. 6 новых checker-тестов и 4 execution-теста, OpenJDK17/LLVM23.1.6/QEMU6.2 в WSL Ubuntu22.04.
- Self-review завершён: table signatures, terminator-flow/for/borrow, рекурсия/импорты/short-circuit/sizeof, saved masks и aliases. Физическая плата не проверялась.
- Обновлены README/TEST_MATRIX, T-39 и roadmap L1–L4; прежние незакоммиченные материалы roadmap сохранены. Commit/push не выполнялись.
