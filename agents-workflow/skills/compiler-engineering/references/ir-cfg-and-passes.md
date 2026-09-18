# IR, CFG, SSA, and pass invariants

## CFG

- Entry block is explicit. Every block ends in exactly one terminator.
- Successor and predecessor relationships agree after every structural edit.
- Unreachable blocks have a stated policy: retained for diagnostics or removed by
  a dedicated pass.
- Dominators, loops, liveness, and dataflow facts are invalid after relevant edits
  unless incrementally updated and proven preserved.

## SSA

- One definition per value; definition dominates every ordinary use.
- Phi/block arguments are ordered consistently with predecessor edges and carry
  compatible types.
- Critical-edge splitting and block cloning update phi inputs atomically.
- Memory effects need an explicit model; scalar SSA alone does not prove aliasing.

## Transform pass contract

Record for each pass:

1. accepted IR level and required canonical form;
2. analyses required and preserved;
3. operations/regions it may mutate;
4. semantic assumptions such as overflow, aliasing, and side effects;
5. postconditions and verifier invoked;
6. termination measure for iterative rewrites.

Canonicalization patterns should be local, cheap, convergent, and independently
semantics-preserving. Optimization profitability belongs in a costed pass, not in
the verifier or language-correctness path.
