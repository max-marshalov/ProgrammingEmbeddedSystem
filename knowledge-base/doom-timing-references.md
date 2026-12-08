# Doom port: game speed and frame rate — reference approaches

Status: research note, 2026-11-26.
Scope: how Doom ports and small-screen ports keep simulation speed independent of
display frame rate; what the Luch port does now; recommended direction.
Model: `opencode-go/deepseek-v4.1-flash`.
Branch: `feature/doom-port`, HEAD `4cd1be131c`.

## Question

The flash entry currently runs exactly one simulation tick per display frame:

- `examples/doom/src/entry_flash.luch:19-53` — `while true` reads input, moves,
  calls `player.tick()` once, renders, then `platform.flush()` blocks on the
  SSD1306 I2C transfer.
- `examples/doom/src/platform_flash.luch:267` — `ticks()` reads
  `0x10008408`, but nothing increments that word. SysTick is not configured and
  no other time source feeds it.

Therefore 15 fps means 15 ticks/s, 24 fps means 24 ticks/s. Doom's simulation is
35 ticks/s, so the port runs at 43–69% of Doom speed. Does a slower frame make
the game slower, and how do reference projects avoid or accept that?

## References

### Chocolate Doom: fixed 35 Hz tics, no delta time

Chocolate Doom keeps the simulation at the original 35 tics/s:

- `/tmp/doom-refs/chocolate-doom/src/i_timer.c:25-42` — `I_GetTime()` converts
  milliseconds since start to 1/35-second tics:
  `return (ticks * TICRATE) / 1000;`.
- `/tmp/doom-refs/chocolate-doom/src/d_loop.c:120-137` — `GetAdjustedTime()`
  returns the same 35 Hz clock.
- `/tmp/doom-refs/chocolate-doom/src/d_loop.c:673-790` — `TryRunTics()` computes
  `availabletics` from the wall clock, chooses `counts`, waits for at least one,
  then runs that many `RunTic()` calls. There is no per-entity `delta`.
- `/tmp/doom-refs/chocolate-doom/src/d_loop.c:49-53` — `MAX_NETGAME_STALL_TICS`
  is 5; this is a netgame stall bound, not a general catch-up cap.
- `/tmp/doom-refs/chocolate-doom/src/doom/d_main.c:454-485` — `D_DoomLoop()`
  calls `TryRunTics()` and otherwise renders as fast as the platform allows.
- `ticdup` (`d_loop.c:92-94`, `:760-790`) is a network/demo duplication factor,
  not a frame-rate fallback.

Property: game speed is tied to wall-clock time, not to render rate. A slow
renderer causes more tics to be run in one `TryRunTics()` call (catch-up), not a
slower game. The cost is a possible death spiral if one frame cannot keep up;
vanilla Doom has no interpolation, so the display simply shows the latest state.

### doom-nano / esp32-doom: frame cap plus delta scaling

Both small raycaster ports target ~15 fps and scale movement by elapsed time:

- `/tmp/doom-refs/Doom-run-on-Arduino-Pro-Mini-and-SSD1306/Code/doom-nano/constants.h:39`
  — `FRAME_TIME 66.666666` ms (~15 fps).
- `.../display.h:59-68` — `fps()` busy-waits until `FRAME_TIME`, then
  `delta = (millis() - lastFrameTime) / FRAME_TIME`.
- `.../doom-nano.ino:701` — calls `fps()` once per main-loop iteration.
- `.../doom-nano.ino:726,785` — rotation and player velocity are multiplied by
  `delta`; `:301-302` does the same for enemies.
- `esp32-doom/display.h:74-84`, `esp32-doom/Doom.ino:749,777,845` — same
  approach in the ESP32 fork.

Property: if a frame takes longer than 66.7 ms, `delta > 1` and the next step is
larger, so average speed is approximately preserved. This is **not** a fixed
timestep: collision, AI and weapon logic still advance once per frame, and a
large `delta` can tunnel through walls or change gameplay. The project explicitly
notes places where `delta` is not applied yet
(`doom-nano.ino:246` — "Todo: use delta here").

### 1-bit-doom-stream: decoupled emulator and display

This project does not run a game loop on the microcontroller:

- `/tmp/doom-refs/1-bit-doom-stream/README.md:21-24` — Doom runs in the browser
  via js-dos; the ESP32 is a 128×64 display over WebSocket, 15–20 fps.
- `/tmp/doom-refs/1-bit-doom-stream/data/js/app.js:384-388` — the stream loop is
  scheduled with `setTimeout(..., 1000 / targetFps)`, default 24 fps.
- `.../app.js:400-427` — if the stream stalls for more than 1 s, it skips frames
  for 2 s and lets DOSBox "catch up silently"; it does not slow the emulator.
- `.../websocket-client.js` — backpressure drops frames instead of queuing them.

Property: game speed is owned by js-dos at its own clock; the display path can
drop or delay frames without changing game speed. This is the cleanest separation,
but it requires an emulator/independent game clock, not a bare-metal loop.

## Comparison

| Project | Simulation clock | Frame-rate coupling | Catch-up | Physics model |
|---|---|---|---|---|
| Chocolate Doom | fixed 35 Hz from `SDL_GetTicks` | no | multiple tics per call | fixed tic, no delta |
| doom-nano / esp32-doom | ~15 fps loop | yes, scaled by `delta` | no | per-frame, delta-scaled |
| 1-bit-doom-stream | js-dos owns game clock | no | drops/skips display frames | emulator |
| Luch port now | one tick per loop | **yes** | none | fixed per-frame step |

## Implication for the Luch port

Current behavior is the worst of the three: it has neither fixed-timestep
catch-up nor delta scaling. The renderer and blocking I2C flush directly define
the game clock. That also means:

- Movement, turn rate, door/lift timers, monster attacks, weapon cooldowns and
  damage timing all slow down together.
- Input is sampled once per frame; at 15 fps a held key is effectively sampled
  15 times/s.
- The QEMU tape path is unaffected: `entry_qemu.luch` consumes one tape frame and
  calls one `player.tick()` per frame. It is deterministic by construction and
  does not model wall-clock time.

## Recommended direction

Prefer Doom's fixed-timestep model, not `delta` scaling. The engine is integer,
collision is per-tick, and doors/lifts/AI expect 35 Hz semantics.

1. **Add a real time source first.** `platform_flash.ticks()` currently reads an
   unmaintained CCM word. Configure SysTick for 1 ms (or use the DWT cycle
   counter) and update a monotonic millisecond counter; test it on QEMU and,
   when available, on the board.
2. **Accumulate time in `entry_flash`:**
   `acc += now_ms - last_ms; while acc >= 1000/35 { player.tick(); acc -= 1000/35; }`
   Run input/movement/actions on the simulation tic, render once per display
   frame.
3. **Cap catch-up per frame.** At 15 fps Doom needs ~2.33 tics/frame. Allow at
   most 2–3 tics per frame; if the accumulator is still behind, discard the
   excess rather than spiral. This makes low fps slow down gracefully instead of
   freezing in a catch-up loop.
4. **Latch edge actions.** `use`/`fire` should fire on the first tic of a frame,
   not once per catch-up tic; held movement may be applied per tic.
5. **Measure the budget.** I2C transfer is ~23 ms/frame at 400 kHz; at 15 fps
   the frame budget is ~66.7 ms, leaving ~43 ms for 2–3 simulation tics plus
   rendering. If that does not fit, lower the simulation rate deliberately
   (e.g. 24 Hz) and document the deviation, rather than letting fps define it.

Alternative: delta-scale every subsystem, as doom-nano does. It is simpler and
keeps average speed, but it changes collision/timer semantics and makes the
Doom-derived behavior harder to validate. Not recommended for this port.

## Verification

- `test_walk`/`test_walkthrough` use the QEMU tape and must stay deterministic;
  a flash-only accumulator must not change them.
- Add a QEMU probe for the flash loop with a synthetic millisecond counter: feed
  66 ms per frame, expect 2 tics; 41 ms, expect 1; 200 ms, expect the cap and a
  discarded remainder.
- On hardware, measure actual loop time and I2C flush separately; the target is
  15–24 fps at 400 kHz, minimum 10 fps. Board is currently unavailable.
