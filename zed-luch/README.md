# Luch for Zed

Zed extension for the Luch embedded language: Tree-sitter syntax, language
server, project tasks and GDB remote debugging.

## What is included

- `zed-luch/tree-sitter-luch/` - grammar, generated parser and corpus tests.
- `zed-luch/languages/luch/` - language config, highlights, brackets, indents
  and outline queries.
- `zed-luch/server/proxy.js` - a small LSP proxy around
  `vscode-luch/client/server.js`. The proxy forwards every message, adds
  `definitionProvider`, and answers `textDocument/definition` itself.
- `zed-luch/scripts/` - task helpers for the compiler, QEMU and OpenOCD.
- `.zed/tasks.json` and `.zed/debug.json` - project-local Zed tasks and GDB
  attach scenarios.

`vscode-luch` itself is not modified.

## Prerequisites

- Zed 1.32.0 or newer; the extension is built for `zed_extension_api` 0.7.0.
- Node.js on `PATH` and `vscode-luch` dependencies installed:
  `npm --prefix vscode-luch install`.
- A built compiler JAR:
  `cd compiler && sh mvnw -Dkotlin.compiler.daemon=false package`.
- For firmware: LLVM 23.1 (`clang`, `ld.lld`, `llvm-objcopy`) in
  `LUCH_LLVM_BIN` or `/usr/lib/llvm-23/bin`.
- For QEMU debugging: `qemu-system-arm`, Python 3 and `gdb-multiarch`.
- For OpenOCD debugging: `openocd` and a board config.

## Install as a dev extension

1. Commit the grammar (or point `[grammars.luch]` at a dedicated grammar
   repository). Zed checks out the grammar repository at `rev`; it does not
   read uncommitted files. The manifest uses this checkout's Git repository
   with `path = "zed-luch/tree-sitter-luch"`.
2. In Zed, run `zed: install dev extension` and choose `zed-luch/`.
3. Open a `.luch` file. The language is reported as `Luch`.

For local offline testing of uncommitted grammar changes, you can
temporarily point `repository` in `zed-luch/extension.toml` to a local Git
repository and an explicit commit SHA (avoid `HEAD`). Before committing, restore
the remote repository URL and commit/branch `rev`.

The LSP proxy starts the existing Node server with `--stdio`. It adds Go to
Definition and forwards completion, hover, symbols, folding ranges and
diagnostics. The definition fallback works without the compiler JAR; other LSP
features need `vscode-luch/node_modules` and the JAR.

## Tasks

`task: spawn` lists the project tasks. The main ones are:

- **Luch: compile current file to LLVM IR** - writes
  `.zed/build/<file>.ll`.
- **Luch: build QEMU debug fixture** - builds the debugger fixture to
  `.zed/build/firmware.bin` and `.elf`.
- **Luch: build F4 Discovery firmware** and **debug lab** - use the existing
  example build scripts.
- **Luch: start QEMU debug server** - runs
  `compiler/tools/luch_debug.py ... --serve 3334` and keeps it running.
- **Luch: start OpenOCD** - starts the F4 Discovery OpenOCD config.

Use `LUCH_JAR`, `LUCH_LLVM_BIN`, `LUCH_QEMU` and `LUCH_OPENOCD` to override paths.

## Debugging

Start the server task first, then pick a `Luch: attach ... (GDB)` scenario in
the debug panel. QEMU uses `127.0.0.1:3334`; OpenOCD uses `127.0.0.1:3333`.
Zed finds ARM GDB through PATH or the user's GDB adapter settings.
See [the workspace debugging guide](../.zed/README.md) for executable paths
and the Python-based QEMU profile on port 3335.
The GDB scenarios attach to the matching `.elf`, not to the `.bin`, so line
breakpoints and DWARF variables work.

`luch_debug.py --serve` binds only to loopback. Finish the session and stop the
server task before rebuilding: the emulator runs a snapshot of the image taken
when the server starts.
