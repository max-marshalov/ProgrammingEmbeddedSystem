# Knowledge Base

Verified facts with source cards, checked **before** going to the
internet or re-reading third-party code. An entry here is a claim
someone already paid for with an experiment.

## Index

- [Игровой цикл и SDK-дисплей/клавиатура](../research/2026-11-12-sdk-tetris.md) — источники и распиновка для T-42.

| Card | Covers |
|---|---|
| [ITMO CLAB contract](itmo-clab-contract.md) | Buffers, checksum, event encoding, clock, limits, termination. What the loading service requires of an image, measured on the stand |
| [Standalone SDK-1.1M F427](sdk11m-f427-stand.md) | Identity, reset clock, PLL, memory map, flash, UART6, trace, DWARF, faults, IRQ, OpenOCD. What the real F427 board does without cLab |
| [STM32F427 GPIO and LED1](stm32f427-gpio.md) | Register offsets, GPIO clock, SDK-1.1M LED mapping, and evidence limits |
| [Compiler and Cortex-M4 verification](core-compiler-verification.md) | LLVM arithmetic, volatility and ELF checks; FPU and stack verification limits |
| [STM32 interrupt ABI](stm32-isr-abi.md) | Cortex-M exception entry, return, vector layout and verification boundaries |
| [STM32F427 USART6 DMA](stm32f427-usart6-dma.md) | DMA2 stream/channel mapping, buffer regions, register ordering and evidence limits |
| [STM32 atomic evidence](stm32-atomic-evidence.md) | LLVM ordering, Cortex-M exclusive retry and memory-type boundaries |

## How to add a fact

1. One card per subject, one entry per fact.
2. An entry states the claim, the value, the source, and **how it was
   verified** — stand or QEMU. An entry with no verification is not
   admissible here.
3. Source is a path into `docs/vendor/` with a line, or a named probe
   from `experiments/clab-probe/`. Never a recollection.
4. Contradictions are recorded as contradictions, with both sides and a
   verdict, not silently resolved.
5. Facts inferred rather than measured are marked as such and say what
   would settle them.

## What does not belong here

Hypotheses, including failed ones. Those stay in the verification log at
`experiments/clab-probe/HYPOTHESES.md`, which records all fourteen
hypotheses of the contract experiment with their outcome. This
directory keeps what survived; that file keeps what happened.

Requirements and design rationale are in `docs/requirements.md` and
`adrs/` respectively. This directory is neither.
