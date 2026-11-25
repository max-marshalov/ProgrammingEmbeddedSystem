# Doom M6 walkthrough review

Date: 2026-11-25
Model: `opencode-go/deepseek-v4.1-flash`
Verdict: **FAIL**

The only passing walkthrough uses `player.set_radius(1)` and a route that leaves the playable map: 95.4% of E1M1 and 40.4% of E1M2 sampled length is outside every sector, crossing one-sided walls and a 40-unit passage. With radius 16 it stalls at E1M1 line 3 / exit corridor and does not complete. Exit use also lacked front-side/trace (fixed after review). The test validates self-reported counters, not legality. Current `tools/route.py` builds a sector graph and A* local paths, but radius-16 route generation/validation is still unsolved; `test_walk.sh` remains radius-1-era and must be rewritten.
