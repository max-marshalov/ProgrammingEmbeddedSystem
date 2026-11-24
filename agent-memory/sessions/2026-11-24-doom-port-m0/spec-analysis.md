# Spec Analysis

## Explicit Requirements
- M0 создаёт/обновляет `research/doom-port-status.md` с: платформенным
  контрактом, точными командами, бюджетом QEMU/F427, WAD-планом E1M1,
  матрицей референсов, чеклистом M0–M5, проверкой gate-reviewer.
- В статусе: что решается без пользователя, когда останавливаться, формат
  блокера, PASS-only приёмка вех, M6 не блокирует M1–M5, `docs/` не
  редактируется, push не делается.
- Проверить toolchain (JDK, LLVM, QEMU, Maven, kotlin-lsp), запустить
  `sh ./mvnw -ntp clean verify` и QEMU smoke.
- В конце — коммит и показ артефактов. После M0 остановиться.

## Inferred Requirements
- Формат кадра и WAD-структуры должны быть зафиксированы до кода, иначе
  M1–M4 начнут расходиться.
- Бюджет должен проверяться символами линкера, а не размером `.bin` (padding).
- QEMU-профиль — F405, значит F427-периферия проверяется только сборкой.

## Chosen Defaults
- Кадр: 1024 B, `(y>>3)*128+x`, бит `1<<(y&7)`, 1 = lit; PBM P4 — источник,
  PNG производный; sha256 по PBM.
- Артефакты: `compiler/examples/doom/artifacts/`, сборка `compiler/target/doom/`,
  исходники `compiler/examples/doom/`.
- WAD: sideDef редуцирован до `sector` (2 B), sector — до 10 B, things
  фильтруются до type 1 и 3004.
- Геометрия коммитится как `e1m1.luch` + манифест; WAD — нет.
- Гейт QEMU: `_ebss - 0x20000000 + 2048 ≤ 131072`; F427:
  `__image_end - 0x08000000 ≤ 2097152`, `_ebss - 0x20000000 + 2048 ≤ 196608`.

## Acceptance Criteria
- `clean verify`: 271 test, 0 failures/errors/skips; QEMU smoke state=2.
- Все разделы статуса заполнены, числа совпадают с линкерами и
  `specs/2026-10-29-standalone-f427.md`.
- gate-reviewer возвращает `VERDICT: PASS` для M0.
- Коммит содержит только артефакты M0, `docs/` не изменён, push отсутствует.

## Out of Scope
- Игровой код, `examples/doom/main.luch`, рендер, ввод, мобы (M1+).
- Железо и периферия F427 (M6).
- Расширения языка: при необходимости — отдельный процесс handoff.
