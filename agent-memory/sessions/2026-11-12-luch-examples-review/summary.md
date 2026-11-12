# Проверка PR #2

- Работа начата: R-EXAMPLES-1, примеры и проверка компилятора.
- Ветка получена через HTTPS, SSH-ключ не принят сервером; GitHub CLI авторизован вне sandbox.
- Добавлены три примера и два отрицательных случая, LanguageExamplesTest: 2 passed, 0 skipped, host O0/O2.
- Базовый verify: 244 теста, 0 ошибок, 61 пропуск из-за недоступного ARM LLVM/QEMU; полнота ревью большого PR не подтверждена.
- После авторизации gh проверены PR и удалённые head/base: изменений нет, GitHub checks отсутствуют. Добавлены отрицательные примеры dangling и use-after-move; повторный LanguageExamplesTest: 2 passed, 0 skipped.
- Ubuntu-22.04 WSL: установлены JDK 17, Maven, LLVM 23.1.6, QEMU 6.2 и python-is-python3. Первый прогон выявил отсутствие команды python и преждевременное закрытие QMP после quit; исправлен probe. Чистый verify: 246 passed, 0 failed/skipped.
- Коммиты e8859f9, 03a1da7, 48d2b4e отправлены в feature/luch-compiler-qusae; PR #2 слит в language/base_func merge-коммитом 28bf0d6. Физический STM32 не проверялся.
