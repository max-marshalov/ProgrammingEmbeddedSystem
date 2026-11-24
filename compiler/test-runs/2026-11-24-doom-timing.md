# Doom timing (SysTick accumulator) verification

- **Date:** 2026-11-24
- **Command:**
  - `cd compiler && LUCH_LLVM_BIN=/usr/bin LUCH_QEMU=/usr/bin/qemu-system-arm sh ./mvnw -ntp clean verify`
  - `java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar examples/doom/main.luch --profile qemu --llvm-bin /usr/bin -o target/doom/doom-qemu.bin`
  - `python3 examples/doom/tools/demo_check.py --qemu /usr/bin/qemu-system-arm --bin target/doom/doom-qemu.bin --elf target/doom/doom-qemu.elf --pbm target/doom/e1m1.pbm --png target/doom/e1m1.png --intermission --expect-state 2 --expect-tick 300 --expect-status 2 --expect doom_player_hp=49 --expect doom_armor=24 --expect doom_kills=3 --expect doom_pickups_taken=6 --expect doom_key=1 --expect doom_exit=1 --expect doom_intermission=1`
  - `python3 examples/doom/tools/timing_check.py --qemu /usr/bin/qemu-system-arm`
  - hardware variant: `cp -a examples/doom /tmp/t2hw && sed -i 's/pub const DEMO_INPUT: bool = true;/pub const DEMO_INPUT: bool = false;/' /tmp/t2hw/demo_input.luch && java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar /tmp/t2hw/main.luch --profile flash --llvm-bin /usr/bin -o /tmp/t2hw/doom-flash.bin`
- **Environment:** OpenJDK 25.0.5, LLVM 23.1.5 (/usr/bin), QEMU 11.1.3, branch `feature/doom-port-timing`.
- **Result:**
  - Suite: `Tests run: 272, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS 25.3 s.
  - Canonical QEMU demo: `state=2 tick=300`, frame `sha256=e11e5d132b6e8b382e9fdd1c24127c16049a568eae677ea9225817425c79fdd7` — byte-identical to the accepted E4 artifact; the demo stays one tick per frame (`DEMO_INPUT = true`).
  - `timing_check.py` → `QEMU state=2`: behind/catch_up/next_last verified on fixed inputs — 0/27 ms → 0 due; 28 ms → 1 due; 200−84 → exactly 4 due, `last` 196, no drop; 140 ms → 5 due → capped 4, dropped to `now`; 1000−84 → 32 due → capped 4; u32 wrap `now=16, last=4294967280` → 1 due, `last` wraps to 12.
  - QEMU image: no SysTick register writes (0 `movw #0xe01x`), no `init_hardware`/`keypad`/`bus` symbols; vector slot 15 holds the linked SysTick handler but the timer is never enabled.
  - Hardware variant flash build (`DEMO_INPUT = false`): main calls `demo_input.init_hardware` + `timing.init_hardware`; `movw/movt` for 0xE000E014/018/010 present; `__luch_irq_15` real handler at 0x80049cc, unused slots default.
  - Sizes: canonical QEMU image 31 968 B (limit 131 072), SRAM high-water 33 688 B, stack 97 384 B; canonical flash image 32 016 B (limit 2 097 152), SRAM 15 816 B, stack 180 792 B; hardware-variant flash image 32 288 B, SRAM 14 620 B, stack 181 988 B; CCM 0 everywhere.
- **Status:** passed

Not verified: the real SysTick cadence (16 MHz HSI, 1 kHz) — QEMU does not model
board timing, so the hardware branch is build-audited only; M6 remains the
hardware gate.
