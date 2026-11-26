# Doom board baseline captured without hardware

Date: 2026-11-26. Branch at capture start: `feature/doom-port`.
No SDK 1.1M debugger serial device was present, so no board command was run.

## Toolchain observed

| Tool | Version |
|---|---|
| OpenOCD | `0.12.0-01004-g9ea7f3d64-dirty` (2026-08-27) |
| GDB | 18.1 |
| Clang/LLVM | 23.1.5 |
| QEMU | 11.1.3 |

The planned debugger serial path
`/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0` was absent.
OpenOCD must use 500 kHz. Factory backup remains external to Git at
`/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`, expected SHA-256
`847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`.

## Recovery artifacts built locally

Command:

```sh
make -s PROFILE=flash427 CLOCK=pll168 PROBE=00_identity -j4
```

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| `experiments/sdk11m-probe/build/flash427-pll168-00_identity/image.bin` | 3500 | `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14` |
| `experiments/sdk11m-probe/build/flash427-pll168-09_flash_info/image.bin` | 6436 | `24219b1740e875763593fdb15cb2152b68e96bfd64547d0a7ba00a100de79a06` |
| `experiments/sdk11m-probe/build/ram427-pll168-17_keypad/image.elf` | 117316 | `cb8b00a406f3c05c9fcd4369afb39298a120f61cd30aa9b12e726db6c977ddaa` |
| `experiments/sdk11m-probe/build/ram427-pll168-24_bus_mix/image.elf` | 117028 | `8f09676eaf567ad16b8606a8ab70364b1059d8bab0017367cafc6e866d326b6a` |

`00_identity` ELF size: text 3500, data 0, bss 3608 bytes. These build
artifacts are local and are not committed.


## Prepared Doom artifacts

The flash profile and combined image were rebuilt after the board-readiness
review fixes:

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| `examples/doom/build/doom-flash.bin` | 102352 | `d248008e0efb245fece40d7acc43fa3a3cca16b19fc54f304be4c8fd442ca5d1` |
| `examples/doom/build/doom-combined.bin` | 698158 | `18ff8e78fce177428230e75c13c8af5c355a1c2ed76c3e84e3d18565ae331863` |

The combined image contains 159808 zero padding bytes before the assets.
Firmware ELF sections: text 76860, data 25056, bss 18896; data+bss is 43952
bytes. These files stay local under the ignored `examples/doom/build/`
directory.

## Doom asset baseline

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| `examples/doom/assets/doom_assets.bin` | 436014 | `08841ea05c8ca9269bf3d9b7143b19c522ac81b586ad070a5e6198c13022ba46` |

The combined flash image layout is fixed: firmware at `0x08000000`, zero
padding to `0x08040000`, then the 436014-byte asset container. With the current
asset file the combined image is 698158 bytes (`0xAA72E`) and ends at
`0x080AA72E`, inside bank 1.

## First hardware actions

1. Cold power-cycle; do not write option bytes.
2. Program `00_identity` once and verify its 3500-byte readback/hash.
3. Confirm UART identity and `DEV_ID 0x419`.
4. Run RAM `17_keypad`, then RAM `24_bus_mix`.
5. Only then program the combined Doom image once.

The complete commands and T-13 protocol are in
[`examples/doom/BOARD_RUN.md`](../../examples/doom/BOARD_RUN.md).
