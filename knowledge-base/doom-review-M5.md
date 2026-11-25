# Doom M5 review (gameplay)

Date: 2026-11-25
Model: `opencode-go/deepseek-v4.1-flash`
Verdict: **FAIL** (snapshot before the latest fixes; re-review not run)

Fixed after the review: probe `sprite_ids` symlinks, key pickup (`is_key`), red door 28, chainsaw code 13 and sprite `SAWG`, barrels/lamps excluded from pickups, exit front-side + trace, monster attack line-of-sight and wall collision, nearest-target hitscan, armor absorption, soulsphere/armor bonus codes.

Still open (not verified): line/sector specials 9/36/46/48/62/88/103, lifts/step limit/floor height, full HUD (armor/messages/weapon), `doom_flash` level transition, `test_m4` combat probe currently fails after the LOS change (probe placement is behind geometry), no QEMU tape transition test. `doom_qemu` 55,808 B; `doom_flash` 57,136 B.
