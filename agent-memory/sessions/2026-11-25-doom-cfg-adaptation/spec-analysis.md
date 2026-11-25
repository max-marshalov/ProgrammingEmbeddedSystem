# Spec Analysis

## Explicit Requirements

- Изучить последние изменения компилятора и текущее состояние порта.
- Запланировать адаптацию порта Doom к условной компиляции.
- Код в этой сессии не менять.

## Inferred Requirements

- План должен быть исполнимым: файлы, порядок, проверки, acceptance.
- Учесть, что cfg в импортированных модулях сейчас не работает.
- Не ломать M0–M4/M7 и не выдавать M6 за исправленный.

## Chosen Defaults

- Отдельная спека R-CFG-2 для компиляторного пробела.
- Отдельная спека R-DOOM-2 для раскладки порта.
- `src/main.luch` + `entry_qemu.luch`/`entry_flash.luch`.
- Probes: `src/probes/probe_*.luch`, `dispatch.luch`, `--feature probe` +
  `--feature probe_<name>`.
- Общие модули: `#[cfg(profile = "flash")] platform_flash as platform;`
  иначе `platform_qemu as platform`.

## Acceptance Criteria

См. R-DOOM-2 AC1–AC7 и T-20261125-doom-cfg AC1–AC7: нет symlink; один
main; qemu/flash IR изолированы; probe по feature; size/perf; mvn без
известного M6; README.

## Out of Scope

M5/M6, геймплей, ассеты, железо, блочный cfg, `cfg_attr`, `docs/`.
