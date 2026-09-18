# Canonical research query

What is missing from each skill in the `agents-workflow/skills` bundle (21 authored
skills + 2 vendored sets), and what would be genuinely useful to add, judged against
current (2026) authoritative guidance on agent skills?

Sub-questions:
1. What does the current Agent Skills standard / Anthropic skill-authoring guidance
   specify that this bundle does not yet use (frontmatter fields, allowed-tools,
   metadata, progressive disclosure, evaluation)?
2. Per skill, what concrete content gap exists relative to its own stated domain?
3. How must skills be adapted so they work for Claude agents (Claude Code, API
   skills, plugins) and for GLM agents (Zhipu GLM-4.5/4.6, GLM coding plan via
   Claude Code / z.ai CLI, OpenAI-compatible tool calling)?
4. What portability constraints differ between Claude and GLM (context window,
   instruction following, tool-call format, skill discovery path)?
