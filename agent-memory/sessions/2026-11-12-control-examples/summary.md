# Программы для control-builtins
- T-40 / R-CONTROL-EXAMPLES-1 начата. Локальные сведения и материалы ARM, LLVM, QEMU просмотрены.
- Добавлены 8 программ: masks, critical-exits, pending, barriers, trap/unreachable и их critical-варианты. Все выполнены в QEMU; 4 возвращают state2, 4 — state4 и коды20/21.
- Исправлена гонка наблюдателя state3→state4; два детерминированных Python-теста прошли. Итоговая CLI-команда повторно выполнила все программы без ошибок.
- Полный clean verify: 264 passed, 0 failures/errors/skips; LLVM23.1.6/QEMU6.2, WSL Ubuntu22.04. Audit: research/notes/2026-11-12-control-self-audit.md.
- Существующие незакоммиченные изменения T-39/roadmap сохранены; docs не изменены; физическая плата не проверялась, commit/push не выполнялись.
