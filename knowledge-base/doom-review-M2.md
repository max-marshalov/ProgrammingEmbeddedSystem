# Doom M2 runtime review

Date: 2026-11-25
Model: `opencode-go/deepseek-v4.1-flash`
Verdict: **PASS**

Blockmap was initially read as a byte offset; fixed to word index `entry*2+2` with 0xFFFF terminator. `probe_map` wireframe and separate `probe_blockmap`; QEMU/host frames identical (1188 pixels); E1M2 block (20,10) count 6, first 8, second 101; E1M1 (0,0) count 0.
