# T-20261125-doom-video - GIF/видео текущего рендера Doom из QEMU

- **Status:** done
- **Spec:** R-DOOM-1
- **Issue:** #16
- **Blocked by:** none for QEMU; аппаратная запись ждёт плату
- **Model:** opencode-go/deepseek-v4.1-flash

## Description

Сделать воспроизводимый ролик того, что сейчас рисует Doom в QEMU:
несколько секунд игрового кадра 128×64, 1 бит, с HUD, дверями, лифтами и
переключением оружия/маршрута. Результат — GIF и/или MP4, исходные кадры
остаются 1-битными.

Это продолжение `tools/capture_frames.py`, который снимает один статичный
кадр. Ролик должен сниматься из настоящего QEMU, а не из host-рендера;
host-рендер допустим только как эталон/fallback для длинных клипов.

## Границы

- Только QEMU-профиль; flash-профиль и плата не меняются.
- 1 бит на пиксель, 128×64; PNG/MP4 — представление, исходник — QEMU-кадр.
- Первый результат: 2–4 клипа по 2–3 секунды; полный проход
  E1M1 → E1M2 добавляется отдельным stream-режимом (V4).
- Звука, интерфейса и монтажа нет.
- Сгенерированные `captures/*.gif`, `*.mp4`, `*.raw` не коммитятся.

## Рекомендуемое решение

Один запуск QEMU, кадры копятся в памяти, затем один `pmemsave`.

1. Новый `src/probes/probe_video.luch` читает tape:
   `map`, `start_tick`, `frames`, `stride`.
2. Запускает `player.spawn(map)`, `actors.init()`, `render.init()`,
   `autopilot.reset(map)`.
3. Прокручивает `start_tick` тиков без рендера, затем на каждом
   захватываемом тике делает `autopilot.step()`, `player.pickup()`,
   `player.tick()`, `render.set_camera()`, `render.frame()`, `hud.draw()`.
4. Копирует 1024 байта кадра в буфер:
   `VIDEO_BASE = 0x2001C000`, `VIDEO_MAX = 12`, `VIDEO_BYTES = 12 * 1024`.
   Это 32 кадра при 15 fps = 2.1 с. Буфер кончается на `0x2001E000`,
   оставляя 8 КиБ стека до `0x20020000`.
5. В `0x10008410` пишет фактическое число кадров и завершает `state=2`.
6. `tools/capture_video.py` собирает `probe_video`, кладёт tape,
   запускает `qemu_probe.py --state 2`, снимает
   `0x10008410:4` и `0x2001C000:12288`, режет по 1024 байта и кодирует
   GIF/MP4 через `ffmpeg` (Pillow — fallback для GIF).
7. `tests/test_video.sh` проверяет 8-кадровый клип: число кадров,
   128×64, непустой кадр, разные первый/последний кадры, повторяемость.

### Почему не покадровый запуск QEMU

Запускать QEMU на каждый кадр (`repeat=N`, dump последнего) — это O(N²)
работы и 32 отдельных загрузок. Для статичных картинок это приемлемо,
для ролика — нет. Вариант с gdb/QMP breakpoint на каждый кадр тоже
сложнее и медленнее; оставляем как аварийный fallback.

### Полный проход через gdb (V4)

`probe_stream.luch` рендерит кадр каждый тик и пишет счётчик в
`0x10008410`; `tools/capture_stream.py` запускает QEMU с `-S`, ставит
hardware watchpoint на счётчик, читает `0x10008000:1024` после каждого
кадра и продолжает. Буфер в SRAM не нужен. Один прогон снимает 3336
кадров (222 с при 15 fps); MP4 — основной формат, GIF — опционально.

### Ограничение 32 кадра

32 кадра — сознательный бюджет QEMU-памяти. Если понадобится длиннее:

- несколько сегментов по 32 кадра, склейка в `capture_video.py`;
- или semihosting-стрим: `SYS_WRITE` (0x05) на stdout, QEMU
  `-semihosting-config enable=on,target=native`, без буфера и лимита.
  Semihosting — только QEMU-диагностика, не путь для платы; добавлять
  после первого рабочего GIF, если 2–3 секунды мало.

## Этапы

| Этап | Работа | Результат |
|---|---|---|
| V0 | Зафиксировать формат tape, имена клипов, лимит 32 кадра | этот план |
| V1 | `probe_video.luch`: буфер, прокрутка `start_tick`, копирование кадра, счётчик | один QEMU-дамп с 32 кадрами |
| V2 | `tools/capture_video.py`: сборка, tape, dump, raw→GIF/MP4, `--format gif\|mp4\|both` | команда даёт ролик |
| V3 | `tests/test_video.sh`: 8 кадров, ffprobe, непустота, разные кадры | тест в общем наборе |
| V4 | Клипы: E1M1 spawn/дверь, E1M1 лифт/выход, E1M2 ключ/red door, E1M2 лифт/выход | 2–4 GIF/MP4 и отчёт |
| V4 | gdb-стрим полного прохода: `probe_stream` + `capture_stream.py` | 3336 кадров, один QEMU-запуск |
| V5 | semihosting-стрим (не нужен после V4) | fallback |

## Приёмка

- `python3 tools/capture_video.py --scene e1m1-spawn --format both` создаёт
  GIF и MP4 в `examples/doom/captures/`.
- В ролике 32 кадра, 15 fps (или 7.5 fps при `--stride 2`); исходный
  размер 128×64, выход 512×256 nearest-neighbour.
- `ffprobe` подтверждает размеры, fps и число кадров; первый и последний
  кадры различаются; кадры не пустые.
- Один запуск QEMU на клип; `state=2`, без fault.
- `captures/` в `.gitignore`; `git status` чистый после генерации.
- README и R-DOOM-1/changelog дополнены методикой и ограничением 32
  кадров.

## Риски

- **Память:** `VIDEO_BASE` может пересечься с образом при росте кода.
  `test_video.sh` читает `_ebss` из ELF и падает, если он
  `>= 0x2001C000`.
- **Долгий `start_tick`:** QEMU проходит 3788 тиков примерно за 45 с;
  клип с конца маршрута будет ждать столько же. Timeout теста 180 с,
  для ручных клипов — 300 с.
- **GIF-палитра:** 1-битный кадр требует 2-цветной палитры и
  nearest-neighbour; иначе ffmpeg добавит дизеринг поверх дизеринга.
- **Дубли кадров:** `autopilot` иногда ждёт; одинаковые кадры можно
  выкидывать по hash, но только после проверки, что это не потеря
  действия.
- **Зависимости:** `ffmpeg` есть в системе; если его нет, скрипт
  сохраняет raw и печатает команду. Pillow — только fallback для GIF.
- **GDB:** watchpoint должен быть hardware; software watchpoint на 3336
  остановок будет слишком медленным. `capture_stream.py` проверяет
  наличие `gdb`; QEMU запускается с `-S`.

## Ссылки

- `examples/doom/tools/capture_frames.py` — статичные кадры.
- `examples/doom/tools/capture_stream.py` — полный проход через gdb.
- `examples/doom/src/probes/probe_stream.luch` — поток кадров без буфера.
- `examples/doom/src/probes/probe_render.luch` — один кадр.
- `examples/doom/src/autopilot.luch` — маршрут и действия.
- `examples/doom/tests/test_walkthrough.sh` — 3788 тиков, два уровня.
- `compiler/runtime/tests/qemu_probe.py` — `--state`, `--dump`, `pmemsave`.
