# Reasoning

## Main Decisions
- Локальное знание стенда важнее общих рекомендаций: реальные измерения уже есть в `knowledge-base/sdk11m-f427-stand.md`.
- Первый flash должен нести максимум диагностики. T-13 пока сохраняется как консервативное правило, но требует контролируемой перепроверки; возможный дефект платы — только гипотеза.
- Рекомендован option 2: один combined Doom+diagnostic image; RAM ladder — только sanity check стенда.
- cLab исключён как приёмка: F407, RAM-only 76 KiB, другой completion protocol.

## Tradeoffs
- Минимальный bring-up образ лучше локализует сбой, но требует отдельной сборки.
- Комбинированный self-test + Doom экономит flash-сессии, но усложняет образ.
- RAM-загрузка ускоряет итерации только после размещения ассетов в flash.

## Risks
- Прошить только `doom.bin` и забыть `doom_assets.bin` по `0x08040000`.
- Считать `test_flash_build.sh` доказательством работы I2C/OLED.
- Запускать полную игру без воспроизводимого readback/hash и трассы.
- Использовать cLab как эквивалент SDK-1.1M Type 427.
- После read ACK остаётся снятым; NACK не классифицируется; OLED reset и flush errors не обрабатываются.

## Notes For Future Agent Runs
- Итоговая артефактная рекомендация и acceptance checklist находятся в `research/doom-board-preparation.md`.
- Не считать предложенные исправления уже реализованными: это план подготовки.
