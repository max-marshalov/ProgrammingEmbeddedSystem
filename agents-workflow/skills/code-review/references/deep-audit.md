# Deep Code Audit

## Contents
- Phase 1 — Orient: build a mental model before reading code
- Phase 2 — Comprehend: read with intent to understand logic
- Phase 3 — Analyse: apply structured problem lenses
- Phase 4 — Synthesise: produce the audit report (template included)
- Anti-patterns to avoid during an audit

This mode is for **deep audit**, not routine code review. The difference:

| Code Review | Code Audit |
|---|---|
| Reviews a diff or PR | Audits the full codebase or module |
| Checks correctness of a change | Reconstructs the system's logic and finds latent problems |
| Triggered by a PR | Triggered by suspicion of bugs, a refactor, a security concern, or onboarding |
| Takes minutes to hours | Takes hours to days |

Apply this skill when:
- Onboarding to an unfamiliar module that must be understood deeply.
- A production incident has occurred and the root cause is unclear.
- A module is suspected of having security, concurrency, or correctness issues.
- A major refactor or rewrite is being planned.
- A third-party or inherited codebase needs to be trusted (or not).

---

## Phase 1 — Orient: Build a Mental Model Before Reading Code

**Do not start reading implementation details first.** Reading code without a map produces local observations with no system context.

### 1.1 Establish the Purpose
- What is this module/system supposed to do? Read the README, Javadoc, class-level comments, and any linked spec or design doc.
- If documentation is absent, identify the public API surface and infer the contract from method signatures and test names.
- Write a one-paragraph description in your own words. If you cannot, you do not yet understand the scope.

### 1.2 Map the Entry Points
Find all ways the system receives input or control:
- Public API methods and constructors.
- Spring `@Controller` / `@RestController` endpoints.
- Event listeners, message consumers (Kafka, RabbitMQ, etc.).
- Scheduled jobs (`@Scheduled`, cron).
- Command-line entry points (`main()`).
- Callbacks and hooks registered with external systems.

Entry points are where bugs and attacks enter. Every entry point is a trust boundary.

### 1.3 Map the Data Flow
Trace data from entry point to storage and back:
- Where does input come from? (HTTP, queue, file, DB, another service)
- How is it validated, parsed, and transformed?
- What state does it modify? (DB tables, in-memory caches, files)
- What does it return or emit?
- Draw a rough data flow diagram. Even a text diagram is sufficient.

### 1.4 Identify Dependencies
- External services and APIs called.
- Shared mutable state (singletons, static fields, caches).
- Database tables and their ownership.
- External libraries with non-obvious side effects.

---

## Phase 2 — Comprehend: Read With Intent to Understand Logic

Now read the code — but with a specific technique: **active reconstruction**, not passive scanning.

### 2.1 Read Top-Down, Not File-by-File
1. Start at the highest-level orchestration (service layer, use case class, main flow).
2. For each call, ask: "What contract does this fulfill? What can go wrong here?"
3. Drill into implementations only when you need to verify behaviour, not by default.
4. Resist the urge to read every helper method — skim them first, dive in only on suspicion.

### 2.2 Reconstruct the State Machine
For any stateful component, explicitly reconstruct:
- What states can this object/entity be in?
- What transitions are possible?
- What invariants must hold in each state?
- Are there states that the code can reach but that are logically invalid?

Document the state machine, even informally. State machines that exist only implicitly in code are a primary source of bugs.

### 2.3 Trace Every Error Path
For each method, follow the *unhappy path*, not just the happy path:
- What happens if a dependency throws?
- What happens if a return value is null or empty?
- What happens if this method is called twice (idempotency)?
- What happens if it is called concurrently?
- Is the error logged? Reported? Silently swallowed?

Silent error swallowing is the single most common cause of hard-to-diagnose production incidents.

### 2.4 Annotate as You Go
While reading, create a running audit log in `.agents/context/<module>/audit-notes.md`:
- Sections already understood (summary of what they do).
- Questions raised (behaviour that is unclear or suspicious).
- Smells noticed (potential problems, not yet confirmed).
- Confirmed findings (actual bugs, risks, or violations).

This externalizes your growing mental model and keeps analysis systematic even if the session is interrupted.

---

## Phase 3 — Analyse: Apply Structured Problem Lenses

After building the mental model, apply each lens deliberately. Do not mix lenses — one at a time produces sharper focus.

---

### Lens 1: Correctness & Logic

**Goal: Find code that does something different from what it claims or is expected to do.**

- **Off-by-one errors**: Index bounds, loop termination conditions, pagination.
- **Incorrect comparisons**: `==` vs `.equals()` for objects; floating-point equality.
- **Wrong operator precedence**: Missing parentheses in boolean expressions.
- **Implicit type coercion**: Integer division when float was intended; silent truncation.
- **Incorrect null handling**: Null returned where caller does not expect it; NPE risk.
- **Incorrect empty collection handling**: Code that works on `size() > 0` but breaks on `size() == 0`.
- **Order dependency bugs**: Code assumes operations complete in a specific order without enforcing it.
- **State mutation side effects**: Method that mutates input parameters unexpectedly.
- **Wrong default values**: A field initialized to `0` or `false` that should never be zero/false in production.

---

### Lens 2: Concurrency & Thread Safety

**Goal: Find races, deadlocks, and visibility problems that only manifest under concurrent load.**

These bugs are invisible in unit tests and appear only in production under load. They require mental simulation, not just reading.

- **Unsynchronized shared mutable state**: Two threads reading and writing the same field without coordination. Look for `static` fields, singletons, and instance fields accessed from `@Async` or thread pool tasks.
- **Check-then-act races**: `if (map.containsKey(k)) { map.get(k) }` is not atomic; use `computeIfAbsent`.
- **Incorrect use of `volatile`**: `volatile` ensures visibility but not atomicity. Compound operations (check-then-act, increment) on `volatile` fields are still races.
- **Lock ordering violations**: If two threads acquire locks A and B in opposite orders, deadlock is possible. Map all lock acquisition sequences.
- **Forgotten synchronization**: A method synchronizes on `this` but a sibling method accesses the same state without synchronization.
- **Publishing objects before construction is complete**: Passing `this` to another thread in a constructor.
- **`@Transactional` self-invocation**: Calling a `@Transactional` method from within the same bean bypasses the proxy — the transaction does not apply.
- **Stale caches after transactions**: A cache populated inside a transaction that may be rolled back.
- **Thread pool starvation**: A `@Async` method that itself blocks waiting for another `@Async` result in the same pool.

For each suspicious area: mentally simulate two threads executing simultaneously and ask "can they interleave in a way that corrupts state?"

---

### Lens 3: Security

**Goal: Find vulnerabilities that could be exploited by an attacker — external or internal.**

Use the OWASP Top 10 as a checklist anchor:

#### Input Validation & Injection
- **SQL injection**: String concatenation into queries instead of parameterised statements.
- **JPQL/HQL injection**: Same risk in JPA — use named parameters or `CriteriaBuilder`.
- **Expression Language injection** (Spring): User input flowing into SpEL expressions.
- **Path traversal**: User-controlled strings used in file paths without canonicalisation.
- **Command injection**: User input passed to `Runtime.exec()` or `ProcessBuilder`.
- **XML/JSON injection**: Unescaped user input embedded in XML or JSON constructed by string concatenation.
- **Missing input validation**: No length, format, or range checks on any input that reaches business logic or storage.

#### Authentication & Authorisation
- **Missing authorisation checks**: A service method that performs a sensitive operation without checking if the caller has permission. Read the `@PreAuthorize` / `@Secured` annotations — what is not annotated?
- **Insecure direct object reference**: `GET /orders/{id}` fetches `order` by ID without checking the order belongs to the authenticated user.
- **Privilege escalation paths**: A low-privilege action that, through a chain of calls, reaches a high-privilege operation.

#### Secrets & Credentials
- **Hardcoded credentials**: Passwords, API keys, or tokens in source code or committed config files.
- **Secrets in logs**: Logging objects that contain passwords, tokens, or PII.
- **Weak cryptography**: `MD5`, `SHA-1`, `DES`, `ECB` mode, fixed IVs.
- **Predictable randomness**: `Math.random()` or `Random` used for security-sensitive values instead of `SecureRandom`.

#### Data Exposure
- **PII logged**: Emails, phone numbers, addresses, or any regulated data appearing in log output.
- **Sensitive data in exceptions**: Stack traces or error messages that expose internal paths, query structures, or data values.
- **Over-exposure in API responses**: Returning full entity objects when only a subset of fields should be public.

#### Resource Handling
- **Unreleased resources**: `InputStream`, `Connection`, `EntityManager`, or `Lock` not closed in a `finally` block or try-with-resources.
- **Unvalidated redirects**: `response.sendRedirect(userInput)` without validating the target URL.

---

### Lens 4: Code Smells & Maintainability

**Goal: Find structural problems that will cause bugs when the code is modified.**

Based on Martin Fowler's catalogue and Refactoring Guru:

#### Bloaters (code grown too large)
- **Long method**: More than ~20 lines doing multiple things. Extract into named sub-methods.
- **Large class**: A class with too many fields and responsibilities. Find the hidden classes inside it.
- **Long parameter list**: More than 3–4 parameters. Introduce a parameter object.
- **Primitive obsession**: Using `String`, `int`, `boolean` to represent domain concepts (e.g., `String orderId` instead of `OrderId`).
- **Data clumps**: Groups of fields that always appear together should become their own class.

#### Object-Orientation Abusers
- **Switch/if-else chains on type**: Replace with polymorphism.
- **Refused bequest**: A subclass that overrides parent methods to do nothing or throw — the inheritance is wrong.
- **Temporary field**: A field set only in one code path and `null`/meaningless otherwise.

#### Change Preventers (code resistant to modification)
- **Shotgun surgery**: One logical change requires edits in many unrelated files. Consolidate.
- **Divergent change**: One class changes for many unrelated reasons — split it.
- **Parallel class hierarchies**: Adding a class in one hierarchy always requires adding one in another.

#### Dispensables
- **Dead code**: Methods, classes, or branches that are never reached. They mislead readers and accumulate bugs.
- **Speculative generality**: Abstractions built for "future use cases" that don't exist yet.
- **Duplicate code**: The same logic in multiple places. When it needs to change, it will only be changed in one place.

#### Couplers
- **Feature envy**: A method that uses another class's data more than its own — it belongs in that class.
- **Inappropriate intimacy**: Class A reaches into Class B's private internals.
- **Message chains**: `a.getB().getC().getD().doSomething()` — violates Law of Demeter, creates fragile coupling.
- **God class**: One class that knows and does everything. The system's complexity is hidden here.

---

### Lens 5: Performance & Resource Efficiency

**Goal: Find operations whose cost is non-obvious and will degrade under load.**

- **N+1 queries**: A loop that executes a query per iteration. Use `JOIN FETCH` or batch loading.
- **Missing pagination**: Loading an unbounded collection from the database (`findAll()`).
- **Unnecessary serialisation**: Converting large objects to JSON/XML in a hot path.
- **Blocking in async context**: A `CompletableFuture` or `@Async` method that synchronously blocks (`.get()`, `Thread.sleep()`).
- **Repeated expensive computation**: A calculation done inside a loop that could be hoisted out, or a method called repeatedly with the same input that could be cached.
- **Unnecessary object creation**: New objects created in tight loops (especially byte arrays, StringBuilders allocated repeatedly).
- **Unindexed queries**: Query conditions on columns that are not indexed. Read the JPA entity and find missing `@Index` annotations.
- **Transaction scope too wide**: A `@Transactional` method that does non-transactional work (HTTP calls, file I/O) while holding a DB connection.

---

### Lens 6: Testability & Test Quality

**Goal: Find gaps in the safety net that allow regressions.**

- **Untested public API**: Any public method without at least one test.
- **Tests that always pass**: Tests with no assertions, or assertions that can never fail (`assertTrue(true)`).
- **Testing implementation, not behaviour**: Tests that break when internals change but behaviour doesn't — brittle tests.
- **No edge case coverage**: Tests only cover the happy path. Look for missing tests for: null inputs, empty collections, boundary values, exception cases.
- **Non-deterministic tests**: Tests that depend on time (`new Date()`), random values, or external systems without mocking.
- **Tests that mock too much**: If a test mocks everything, it tests nothing. When every dependency is mocked, the test verifies wiring, not logic.
- **Missing integration tests**: Critical paths tested only at the unit level, with no test verifying that the parts work together.

---

## Phase 4 — Synthesise: Produce the Audit Report

After all lenses have been applied, compile findings into a structured report. Save it to `.agents/context/<module>/audit-report.md`.

### Report Structure

```markdown
# Code Audit Report: <Module Name>
Date: YYYY-MM-DD
Auditor: <name or agent>
Scope: <what was covered and what was not>

## Executive Summary
2–5 sentences: overall health, most critical findings, recommended priority.

## Mental Model
Brief description of what the module does, its entry points, and data flow.
Include a text diagram if helpful.

## Findings

### [CRITICAL] <Finding Title>
**Location**: `ClassName.java:42`
**Description**: What the problem is.
**Impact**: What can go wrong if this is not fixed.
**Evidence**: Code snippet or call trace demonstrating the issue.
**Recommendation**: Concrete fix.

### [HIGH] <Finding Title>
...

### [MEDIUM] <Finding Title>
...

### [LOW / NIT] <Finding Title>
...

## Positive Observations
What the code does well (important for balance and learning).

## Open Questions
Things that are unclear and require author input before a verdict can be made.

## Recommended Next Steps
Prioritised list of actions.
```

### Severity Levels

| Severity | Criteria |
|---|---|
| **CRITICAL** | Can cause data loss, security breach, or production outage |
| **HIGH** | Likely to cause incorrect behaviour under realistic conditions |
| **MEDIUM** | Degrades quality, increases future bug risk, or is a latent problem |
| **LOW** | Smell or style issue; does not affect behaviour today |

---

## Anti-patterns to Avoid During an Audit

- **Reading without a map**: Starting with individual files without first understanding the architecture produces a list of local observations with no system-level insight.
- **Only the happy path**: Bugs live in error handling, edge cases, and concurrent execution — not the main flow.
- **Confirming existing beliefs**: Approach the audit as if the code is guilty until proven innocent, not the other way around.
- **Reporting smells without impact**: Every finding should state *why it matters* — not just "this is a long method" but "this 80-line method has been responsible for 3 production bugs in 6 months because no one can safely modify it."
- **Missing the forest for the trees**: If you spend all time on naming issues and miss the N+1 query that runs on every page load, the audit has failed.
- **Auditing without producing output**: Observations that exist only in the agent's context window are lost. Write findings to file incrementally as you discover them.
