# T-20261126-doom-review-remediation - исправление review-находок Doom

- **Status:** in progress (2026-11-26): R1–R4 done; R5.1–R5.3, sprite map and blockmap commit ordering done; R5.4 tag/mask/WAD, R5.5, R6–R8 open
- **Spec:** R-DOOM-1
- **Parent:** T-20261125-doom-port, T-20261125-doom-m5
- **Review:** knowledge-base/doom-review-branch-2026-11-26.md
- **Issue:** #16
- **Blocked by:** QEMU-часть — нет; flash-проверка на плате — T-17/T-13
- **Model:** opencode-go/deepseek-v4.1-flash

## Goal

Закрыть blocking-находки review `main...feature/doom-port` (HEAD
`efe1cb5`), затем should-fix, не сломав P0-маршрут, P1-геймплей и
измеренные бюджеты. Ветка считается merge-ready только после
повторного review и зелёного полного набора тестов.

Приоритет: сначала то, что делает образ неработоспособным или
гарантированно ломает игру; затем корректность/данные; затем
производительность, тесты и документация.

## Правила работы

- Один пакет работ — один атомарный коммит; тесты и changelog
  R-DOOM-1 при behavior change входят в тот же коммит.
- Перед правкой воспроизвести находку узким тестом/probe или
  зафиксировать её статически (flash/железо). Не чинить «по описанию»
  без проверки.
- `docs/` не изменять; сгенерированные `INDEX.md` не коммитить.
- Референсы читать можно, код не копировать: `/tmp/doom-refs/chocolate-doom`,
  `experiments/sdk11m-probe`, `docs/vendor/SDK_cLAB`; интернет — с
  URL/датой/версией в отчёте.
- Push/PR без явной команды не делать.
- План можно уточнять по мере работы; каждое изменение плана —
  отдельный docs-коммит или часть коммита пакета.

## Проверенный baseline

- `feature/doom-port`, HEAD `06fc589` (review doc), дерево чистое.
- P0/M6: маршрут 202/437 точек, `test_walk` 3338 тиков, конец
  `(-311,2337)`.
- P1/M5: `efe1cb5`; firmware 78,480 B, assets 436,014 B,
  data+bss 35,024 B; host 0.441 ms/frame; P1.8 не закрыт.
- Review: 16 групп, 96 файлов, verdict request changes; 6 blocking
  групп, should-fix по player/actors/specials/renderer/core/tools/tests.

## Порядок работ

Зависимости:

```text
R0 -> R1, R2, R3, R4 (parallel where files do not overlap)
R2 -> R5 (oracle/test gate)
R3 -> R6 (edge cases)
R1/R2/R3/R4 -> R7 (acceptance)
R7 -> R8 (re-review)
```

R0 и R1 можно делать параллельно с R2/R3, но коммиты не смешивать.

## R0. Зафиксировать review-gate и baseline

**Цель:** чтобы исправления нельзя было «подтвердить» старыми
зелёными тестами.

- [ ] Добавить `knowledge-base/doom-review-branch-2026-11-26.md` в
      ссылки `tasks/T-20261125-doom-m5.md` и `doom-status.md` (не
      переписывая исторические claim'ы; пометить «review: request
      changes»).
- [ ] Добавить в `examples/doom/README.md` раздел «Review gate»:
      какие команды обязательны перед merge, какие checks сейчас
      false-pass.
- [ ] Зафиксировать baseline команд одной строкой в task:
      `test_walk`, `test_walkthrough`, `test_m4`, `test_keys`,
      `test_size`, `test_perf`, `test_render`, `test_reference`.
- [ ] Не менять код.

Коммит: `docs(doom): record review remediation gate`.

## R1. Flash: clock, I2C, GPIO, SSD1306

**Blocking:** `platform_flash.luch` не поднимает 168 МГц и не
инициализирует I2C; `entry_flash` уходит в trap.

**Референс:** `experiments/sdk11m-probe/src/clock_pll168.c:24-86`
(проверенная последовательность), `experiments/sdk11m-probe/src/i2c1.c:161-207`
(CCR/TRISE/CR1), `docs/vendor/SDK_cLAB/Core/Src/main.c:153-194`
(PLLM/N/P/Q, APB1/4, APB2/2), `include/board.h:93-126` (offset'ы).

### R1.1 Clock

- `RCC+0x04` (`PLLCFGR`) = `0x04405419`: M=25, N=336, P=/2, Q=4,
  HSE source. Это значение сейчас ошибочно пишется в `CFGR`.
- `RCC+0x08` (`CFGR`) = `0x00009402`: SW=PLL, APB1=/4, APB2=/2.
  Не писать в CFGR PLL-слово и не выставлять SWS вручную.
- `FLASH_ACR` — 5 wait states + prefetch/caches **до** переключения.
- Ждать `PLLRDY` и `SWS=PLL`; при ошибке — fallback HSI и явный
  `false`, без trap в `init`.

### R1.2 GPIO/I2C

- PB8/PB9: MODER=AF, OTYPER=open-drain, OSPEEDR=high, PUPDR=up,
  AFRH=`0x44` (PB8=AF4, PB9=AF4). Текущий `0x4400` — PB10/PB11.
- `CR2.FREQ=42` (APB1 42 МГц).
- Fast mode 400 кГц: `CCR=0x8023` (FS + 35), `TRISE=14`,
  `FLTR=0`; `CR1=PE|ACK` (`0x0401`) после таймингов.
- `SR1` — `+0x14`, `SR2` — `+0x18`; AF очищать чтением SR1/SR2,
  успех — `AF=0`, а не `AF=1`.
- START/STOP — только `CR1`; `DR` — `+0x10`; ждать `TXE/BTF`, а не
  только `BTF` после записи.

### R1.3 SSD1306/PCA9538

- Команды: адрес `0x3C`, control `0x00`; данные: адрес `0x3C`,
  control `0x40`. Не открывать `0x40` как slave-адрес.
- `ssd1306_flush`: page addressing + control byte + 128 data bytes
  в одной транзакции (как `oled.c:185-196`).
- PCA9538 reset/init и keypad — проверить 7-bit адреса (`0x70/0x71`)
  и активный low; `input()` не должен возвращать все кнопки при
  ошибке I2C (fail-closed, не fail-open).

### R1.4 Проверка

- `test_flash_build.sh`: собрать `--profile flash`, проверить
  `llvm-objdump`/map, absence of unresolved symbols.
- Host/static test: таблица offset'ов и значений (`PLLCFGR`, `CFGR`,
  `CCR`, `TRISE`, `AFRH`) в `tests/test_flash_platform.py`; это
  защита от повторной перестановки, не замена плате.
- Плата: T-17/T-13; до неё flash-фикс считается «static verified,
  hardware blocked». Не писать «проверено на железе».

Коммит: `fix(doom): boot the flash target clock and i2c`.

## R2. Renderer: live sectors, backface, middle span, oracle

**Blocking:** двери/лифты не видны; дальние seg'и перекрывают ближние;
middle-span инвертирован; oracle повторяет ошибку.

### R2.1 Live state

- В `render.luch` для высот/света использовать
  `map.floor_height(sec)`, `map.ceiling_height(sec)`,
  `map.sector_light(sec)`; `map.sector()` — только для неизменяемых
  `*_pic`.
- `fill_column`, `draw_seg`, `sky` и camera z должны читать live
  значения; проверить, что `set_floor/set_ceiling/set_light`
  видны в кадре сразу.

### R2.2 Backface и middle

- Cull seg по ориентации: для `seg.side==0` рисовать только если
  камера с front side; для `seg.side!=0` — с back side. Проверить
  на E1M1 room и E1M2 spawn.
- Middle span: `top = min(fsec.ceiling,bsec.ceiling)`,
  `bottom = max(fsec.floor,bsec.floor)`; если `bottom <= top` — не
  рисовать.

### R2.3 Camera

- Один путь `set_camera(x,y,angle)` + `set_view_z(z)` без повторного
  BSP-поиска; `VIEWZ` — единственный источник; clamp `z` к
  `floor..ceiling-4`.
- `render.set_view_z` не должен квантовать иначе, чем `set_camera`.

### R2.4 Oracle/test

- `render_reference.py:334-335` — middle как opening, не union.
- `:312` — near-clip `u` floor/round, как Luch (`ratio16`), не `int()`.
- `test_render.py`: заменить вакуумный bbox на точные пиксели/полный
  кадр для 2–3 сцен; добавить сцену с two-sided middle texture.
- `test_reference.py`: убрать 82-битный допуск; сравнение полного
  кадра с допуском на known rounding, плюс fail на пустой кадр.

Коммит: `fix(doom): render live sector state and align the oracle`.

## R3. Gameplay blockers

### R3.1 Weapon switching/fallback and HUD

- `player.luch`: `owned` bitmask, `switch_weapon(slot)`,
  `next_weapon()`, `best_weapon()`; `fire()` при пустом пуле
  выбирает следующее доступное оружие, а не возвращает `false`
  навсегда; chainsaw — отдельный слот 7.
- Добавить input bit 6 (`next weapon`) и зафиксировать клавишу в
  README; QEMU tape — через API/probe.
- `hud.luch:61-70`: `draw_num5` писать старший разряд первым:
  `x + (digits-1-d)*6`; проверить 1/10/100/200/999.
- `test_weapons`: пулы, fallback, chainsaw→pistol, HUD decode.

Коммит: `fix(doom): restore weapon fallback and hud digit order`.

### R3.2 Portal clearance and projectile ownership

- `blocked()/can_stand()`: проверять opening каждого пересекаемого
  two-sided line (`min ceilings - max floors >= 56`), а не только
  высоты секторов; не проходить в 32-юнитную щель.
- Projectile: спавнить на 16–24 units впереди shooter, хранить
  `PJ_SHOOTER`; в `update_projectiles` пропускать shooter; для
  monster projectile — не проверять монстров-владельцев, только
  игрока/другие цели.
- Rocket wall splash: при `hitwall` наносить splash монстрам в
  радиусе, не только игроку.
- `test_combat`: imp не ранит себя, fireball ранит игрока, rocket
  splash по монстру/barrel, chainsaw range.

Коммит: `fix(doom): enforce portal clearance and projectile ownership`.

### R3.3 Special 36 / W1

- `highest_neighbor_floor` не включает собственный пол; 36 target =
  highest surrounding +8, speed 4, stay.
- В `specials.cross` для 36 сначала `map.line_used(i)` → skip;
  иначе повторное пересечение снова поднимает пол.
- `test_specials`: E1M1 sector 59 floor -40 (не 104), повторное
  пересечение не меняет target, `check` по тикам.

Коммит: `fix(doom): correct turbo-lower 36 and w1 retrigger`.

## R4. Capture/tooling default

- `capture_video.py`: default `--frames 16` (или поднять
  `MAX_FRAMES` и буфер осознанно); help и README синхронно.
- Tape pack: `"<iiIIIIiii"` (style/contrast/brightness unsigned or
  signed per probe; `focal` signed); общий writer с `capture_frames`
  или один формат-константа.
- Валидация `--scale`, `--fps`, `--start-tick` до компиляции/QEMU;
  `ffmpeg` проверять до запуска QEMU.
- `readability_lab --scale 1` и HTML naming; buffer/count — одна
  константа, проверка `_ebss + frames*1024 + stack < 0x20020000`.
- `test_video.sh`: default path, tape signedness, 12 frames,
  `--format gif`/`mp4`.

Коммит: `fix(doom): align video capture limits and tape format`.

## R5. Should-fix: player, actors, specials, data, tools

Каждый пункт — отдельный коммит; не смешивать с blocking.

### R5.1 Player edges

- `use()`/`use_line()`: front side + line-of-sight + 64 range; не
  триггерить через стену.
- `fire_line()`: range/side.
- Unknown pickup: не удалять предмет без эффекта; вернуть
  `false`/оставить LIVE.
- Armor bonus: `ARMOR_CLASS=1` при выдаче; 1/3 и 1/2 absorption.
- Diagonal step: проверять итоговый вектор, не сумму осей; max 24.
- `point_seg_dist2` — i64 или сдвиг до умножения; `can_stand_at` —
  step 24; `sector_at` miss — `NONE`, не sector 0.
- Transition: сбрасывать `RADIUS_NOW`, dead HP, cooldown.

Коммит: `fix(doom): harden player use, movement and pickups`.

### R5.2 Actors

- `wall_near()` — принимать 16.16 и сравнивать в 16.16 или
  сдвигать до world; не i32 overflow.
- Barrels: урон игроку, chain reaction, splash.
- Projectile accessors/sprites: `PROJ_*` getters, `sprite_ids` для
  fireball/rocket/plasma; не рисовать MISSLE-взрыв как полёт.
- Chainsaw — короткий melee range, не 1024.
- `test_combat`: barrel chain, splash, projectile sprite.

Коммит: `fix(doom): correct actor collisions and barrel damage`.

### R5.3 Specials edges

- 46 — только fire, не use.
- `plat_tag/donut_tag`: tag 0 guard; не все сектора.
- `segment_cross`: inclusive endpoints / epsilon; не терять
  пересечение ровно на линии.
- `CROSS_LINES/SCROLL_LINES`: bounds check или динамический предел;
  не портить память.
- Door close: проверять круг игрока, не центр; reverse при занятом
  проёме.
- Plat+floor conflict: один владелец на сектор или приоритет.
- Blink 0: выбирать соседний минимум, не 0.

Коммит: `fix(doom): harden specials state and triggers`.

### R5.4 Core data/assets

- `sprite_ids`: 8/35/48/2028; 17 things; corpse 12/15; rocket
  launcher `LAUN`, player `PLAYW0`.
- `Line.tag` — u16 в map/asset; не обрезать.
- Mask alignment: либо 4-align data, либо mask offset в asset;
  `test_build` проверяет masked texture.
- `map.select()` — commit VIEW после blockmap validation.
- u32 wraparound: `TOTAL` checks через `u64`/safe sub.
- Payload readers: absolute offset bounds.
- WAD parser: `WadError`, zero-count ssectors, seg side/sidedef,
  blockmap length, light range.
- `gen_sprites`: sklearn? no; fixed mapping + test.
- `route.py`: validate USE/FIRE/EXIT front/range; fallback only
  legal points.
- `textures.py`: truncated post — error, не drop.

Коммит: `fix(doom): map remaining things and validate assets`.

### R5.5 Renderer performance

- Sprite post lookup — один проход/индекс, не O(n²).
- Sprites fullbright? Решить по Doom: использовать sector light;
  записать deviation, если оставить.
- Scroll 48 — `map.scroll_x` в `draw_band`.
- `fill_column` overdraw — сначала ZBUF/span, потом plot.
- `test_perf` — порог/регрессия, не только число.

Коммит: `perf(doom): reduce renderer sprite and column overhead`.

## R6. Tests, probes, host, docs

- `test_determinism`: fail на пустых кадрах; сравнение
  непустых.
- `test_size`: `firmware_end <= asset_start`, 192 KiB SRAM + 64 KiB
  CCM, stack/zone watermark.
- `test_video`: `_ebss` у реально запускаемого бинарника; default.
- `test_walk`/`test_walkthrough` — один источник сценария, разные
  проверки; не дублировать QEMU.
- Temp dirs: `mktemp -d` + trap; никаких `$$`/`rm -rf` с
  предсказуемым путём.
- `test_build`: не skip WAD-independent тесты; `test_assets_qemu`
  — fresh build.
- `probe_door`: не переиспользовать `i`; 100 тиков.
- `probe_exit`: добавить в набор.
- `probe_key`: проверить полное открытие/закрытие.
- `render_bench`: `strtoul` + upper bound.
- `qemu_probe`: dump на mismatch.
- Docs: asset build из `DOOM1.WAD`, controls, video 16/32, probe
  count, stale status/numbers, memory map size cell, renderer §6.

Коммиты: `test(doom): close false-pass gaps`,
`docs(doom): document build controls and current status`.

## R7. P1.8 acceptance

- Добавить probes/tests: `test_doors`, `test_lifts`, `test_floor`,
  `test_effects`, `test_weapons`, `test_combat`, `test_hud`,
  `test_transition`, `test_specials`.
- Один QEMU probe на группу; dump в `0x10008460+`; не поднимать
  timeout без измерения.
- Полный набор: `test_wad`, `test_build`, `test_probe`,
  `test_assets_qemu`, `test_runtime`, `test_render`,
  `test_reference`, `test_determinism`, `test_map`, `test_m4`,
  `test_keys`, `test_walk`, `test_walkthrough`, `test_size`,
  `test_perf`, `test_video`, новые.
- Зафиксировать N/A и отклонения в R-DOOM-1 changelog; обновить
  `doom-status` без claim «verified» до повторного review.
- P1.8 коммит: `docs(doom): record M5 acceptance coverage`.

## R8. Re-review

- Повторный review blocking-групп: flash, renderer/oracle,
  weapon/HUD/projectile, specials 36, capture, docs.
- Проверить, что каждый blocking item имеет тест или явный
  hardware-blocked статус.
- Обновить review doc: `Verdict: ...` и список закрытых пунктов;
  не удалять историю.
- Merge gate: полный suite зелёный, diff чистый, no push.

## Acceptance criteria

- [ ] Flash: clock/PLL, I2C, GPIO, SSD1306/SSD1306 flush статически
      соответствуют RM/SDK; `test_flash_build` проходит; плата —
      отдельный blocked-статус.
- [ ] Renderer: двери/лифты/свет видны сразу; backface cull; middle
      span opening; oracle и Luch дают одинаковый кадр в допуске.
- [ ] Weapon: нет soft-lock; fallback/switch; HUD 100/200/999
      корректен.
- [ ] Projectiles: shooter не ранит себя; fireball/rocket/barrel
      работают по Doom.
- [ ] Special 36: floor опускается к highest neighbor +8; W1 не
      pump.
- [ ] Capture: default команда из README работает; tape signed.
- [ ] Should-fix: player/actors/specials/data/tools не имеют
      открытых blocking-подобных дефектов.
- [ ] Docs: build assets, controls, video, status, probe count
      согласованы с кодом.
- [ ] P1.8: все specials E1M1/E1M2 с тестом или записанным N/A.
- [ ] `test_walk`/`test_walkthrough` 2 уровня, 3338 тиков;
      `test_size` 192 KiB SRAM + 64 KiB CCM; `test_perf` без
      деградации >10% без записи.
- [ ] No push/PR; атомарные коммиты; `docs/` не изменён.

## Риски и решения

- **Flash без платы.** Нельзя подтвердить I2C/OLED. Решение:
  статическая проверка по RM0090 + `experiments/sdk11m-probe`,
  отдельный `hardware blocked`, не «verified».
- **Renderer меняет маршрут/видео.** После каждого изменения —
  `test_walk`, `test_render`, `test_reference`; кадры
  перегенерировать, captures gitignored.
- **Weapon input bit.** 6-битный keypad; добавить бит и
  задокументировать; QEMU-тесты через API, не через физическую
  клавишу.
- **Special 36 ломает P0.** Обновлять route actions/waits, не
  подгонять пол под маршрут; `test_walk` в том же коммите.
- **RAM.** Projectiles/expanded HUD/state: измерить `test_size`;
  при перерасходе — сократить массивы, не радиус/карты.
- **Oracle.** Сначала привести oracle к Doom, затем Luch к oracle;
  иначе тест закрепит ошибку.
- **Doom vs SDK.** Приоритет Chocolate Doom v1.9/WAD; отличия
  записывать в changelog R-DOOM-1.

## Ссылки

- `knowledge-base/doom-review-branch-2026-11-26.md` — полный review.
- `tasks/T-20261125-doom-m5.md` — P1 plan/trigger matrix.
- `specs/2026-11-25-doom-port.md` — R-DOOM-1.
- `/tmp/doom-refs/chocolate-doom/src/doom/` — `p_user.c:229`,
  `p_pspr.c:124/148/235`, `p_inter.c:59/239/777`,
  `p_mobj.c:94/970`, `p_map.c:402/478/538/1138`,
  `p_doors.c:247/329`, `p_plats.c:45/137`, `p_spec.c:513/980/1047/1283`.
- `experiments/sdk11m-probe/src/clock_pll168.c:24-86`,
  `src/i2c1.c:161-207`, `src/oled.c:185-196`;
  `docs/vendor/SDK_cLAB/Core/Src/main.c:153-194`.
- Doomwiki: https://doomwiki.org/wiki/Lighting_effects,
  https://doomwiki.org/wiki/Sector.

## Remaining tasks (2026-11-26)

These are the only open items after R1–R6 and the targeted re-review.

### P1.8 acceptance

- [ ] `test_lifts`: E1M2 L178/L715/L869 — floor descends, waits 105 ticks,
  returns; exact target sectors.
- [ ] `test_floor`: E1M1 L308 special 36 — floor reaches highest neighbour +8
  and does not pump on repeat crossing.
- [ ] `test_effects`: sector 7 damage 5 HP per 32 ticks; 8/13 light only;
  secret 9 counts once; light blink returns to neighbour minimum.
- [ ] `test_weapons`: pistol/shotgun/chaingun/rocket/plasma/chainsaw ammo and
  fallback; manual switch input; chainsaw range 64.
- [ ] `test_combat`: projectile owner, rocket wall splash, barrel chain,
  lost soul HP, monster HP table.
- [ ] `test_hud`: decode 1/10/100/200/999, armor, keys R/Y/B, weapon 1–7,
  secret counter.
- [ ] `test_transition`: E1M1→E1M2 carries health/armor/weapons/ammo, resets
  keys/secrets, death restarts.
- [x] `test_specials`: lift 62/88, floor-36 dispatch, damage, GR 46, scroll
  48, donut 9, secret and a basic transition check are exercised
  (`tests/test_specials.sh`).

### Gameplay follow-ups

- [ ] Manual weapon switch: input bit, keypad mapping, probe and README.
- [ ] Barrel chain: accumulate multiple barrel hits per tick instead of one
  `BARREL_X/Y/DAMAGE` slot.
- [ ] Door close: reverse when the player circle or any monster overlaps the
  leaf, not only when the player's center is in the door sector.
- [ ] `actors.point_seg`: add the `len2 >= 65536` shift guard used by
  `player.point_seg_dist2`.
- [ ] Route validator: front-side/LOS/key assertions matching
  `use_line`/`fire_line`; front-side-only action fallback.
- [ ] Test hardening: non-default style/FOV camera; non-empty reference frames;
  flash register pins already added.
