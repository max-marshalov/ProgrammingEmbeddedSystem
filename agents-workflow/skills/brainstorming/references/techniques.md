# Brainstorming Techniques

Load this only when the compact workflow is not enough to generate varied options.

## Divergence Methods
- Tree-of-Thoughts: branch into 2-3 high-level directions, expand each briefly, prune dominated branches.
- Crazy 8s: write 8 short stubs quickly before judging.
- SCAMPER: Substitute, Combine, Adapt, Modify, Put to another use, Eliminate, Reverse.
- Inversion: ask what would guarantee failure, then negate it into constraints.
- First principles: strip the problem to what must be true by physics, protocol, cryptography, or spec.
- Analogical transfer: reuse structure from an isomorphic solved problem.
- Decomposition: split into sub-problems, brainstorm each, recombine.

## Verification Methods
- Chain-of-verification: list explicit check questions and answer from code/spec/source.
- Self-consistency: re-derive the recommendation from a different starting assumption.
- Red-team: attack the favored option with the strongest objection.
- Pre-mortem: imagine it shipped and failed; write the cause and mitigation.
- Six perspectives: user, attacker, maintainer, reviewer, operator, future maintainer.

## Common Failure Modes
- Anchoring: all options are tweaks on the first idea.
- Premature convergence: choosing before verification.
- Fake divergence: different names, same mechanism.
- One-voice review: every perspective says the same thing.
- Unfalsifiable recommendation: no check could prove it wrong.
- Solution looking for a problem: elegant but misses success criteria.

Checklist:
- 4-6 real options.
- Conservative, aggressive, and failure-mode option present.
- Top option verified from repo/spec evidence.
