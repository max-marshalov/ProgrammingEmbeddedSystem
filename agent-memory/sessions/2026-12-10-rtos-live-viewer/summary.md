# Implementation

SDK1 now exports RTDV v1 and eight task names. The bottom panel provides live inspection, a guarded event timeline, screen freeze, JSONL recording and streaming playback. The HALT fallback uses the Luch diagnostic snapshot.

An SDK1 run with WFI and the debug AHB clocks enabled returned six coherent named snapshots and event batches. Capture took up to 80.4 ms at 500 kHz in that run. High event rates can exceed the FT2232 reader bandwidth. Eighteen extension tests passed, including synthetic RTDV, TCP and JSONL cases. The final firmware and adapter builds succeeded. Full hardware acceptance and an interactive run of the packaged UI were omitted at the user's request.
