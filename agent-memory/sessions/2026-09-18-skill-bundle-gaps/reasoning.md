# Reasoning

- Make the validator kind-aware via spec-standard `metadata.kind` rather than
  relaxing the gate: keeps the technology-skill bar while unblocking process skills.
- Surface skills through symlinks (local-only, gitignored) instead of copying, so the
  bundle stays the single source of truth for Claude, Codex and GLM harnesses.
- GLM needs no separate format: it runs on Anthropic-compatible harnesses. The real
  adaptation work is token economy and keeping harness-specific frontmatter non-load-bearing.
