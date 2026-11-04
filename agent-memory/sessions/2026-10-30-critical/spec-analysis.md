# Spec analysis

What the hardware confirms:

- Nested `@critical` maps cleanly to `PRIMASK` save/set/restore.
- All modelled exits restore exactly once; the C model leaves
  `PRIMASK=0` on every path.
- EXTI has one pending bit per line: two edges under one mask collapse
  to one interrupt.
- SysTick loses ticks while masked; `delay_ms` remains correct because
  it polls `COUNTFLAG`, and DWT keeps counting.
- A 200 ms mask overruns a 115200-baud USART6 receiver; 1 ms does not.
- BusFault/UsageFault under `PRIMASK=1` escalate to HardFault with
  `HFSR.FORCED=0x40000000`; the language error code is still 0, so
  `FORCED` is not a language-error marker.

What remains for the compiler (T-14):

- exactly one restore on every control-flow path;
- no double restore or tail-call that skips restore;
- barriers survive `-O2`;
- a callee must not be able to clear the mask;
- the non-volatile static guarantee is unproven, so `volatile` remains
  required for ISR-shared statics.
