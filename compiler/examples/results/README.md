# Example run results

One Markdown file per run, named `YYYY-MM-DD-<slug>.md`, with the metadata
block described in [`../../test-runs/README.md`](../../test-runs/README.md).
The frozen pre-split reports are:

- [`legacy-qemu.md`](legacy-qemu.md) - QEMU example run.
- [`legacy-control-builtins.md`](legacy-control-builtins.md) - control-builtin
  programs.

`compiler/examples/results/INDEX.md` is generated locally and is not tracked:

```bash
python3 compiler/tools/results_index.py
```
