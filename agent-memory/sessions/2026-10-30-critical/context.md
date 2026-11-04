# Context

The user added `@critical` to `docs/language_spec.md` and
`docs/requirements.md` (commit `c3f7bd3`) and asked to correlate the new
semantics with the existing hardware evidence, then to verify the
conclusions on the SDK-1.1M F427.

The verification target was the C model of the intended compiler
sequence: save `PRIMASK`, `cpsid i`, run the body, restore `PRIMASK`.
The compiler does not exist yet, so probes 10-15 test the hardware
semantics, not generated `luch` code.

`docs/` is human-authored and was not edited.
