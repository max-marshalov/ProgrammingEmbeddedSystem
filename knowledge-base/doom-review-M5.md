# Doom M5 review (gameplay)

Date: 2026-11-25
Model: `opencode-go/deepseek-v4.1-flash`
Verdict: **FAIL** (snapshot before the latest fixes; re-review not run)

Fixed after the review: probe `sprite_ids` imports, key pickup (`is_key`), red door 28, chainsaw code 13 and sprite `SAWG`, barrels/lamps excluded from pickups, exit front-side + trace, monster attack line-of-sight and wall collision, nearest-target hitscan, armor absorption, soulsphere/armor bonus codes.

Still open (not verified): line/sector specials 9/36/46/48/62/88/103, lifts/step limit/floor height, full HUD (armor/messages/weapon), flash-entry level transition, `test_m4` combat probe passes after the LOS fix, no QEMU tape transition test. QEMU build 59,536 B; flash build 61,504 B.
