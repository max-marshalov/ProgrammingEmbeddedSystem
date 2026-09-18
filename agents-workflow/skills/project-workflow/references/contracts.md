# Behavioral contracts in EARS notation

Contracts capture the **current, externally observable behavior** of the
system - the truth an agent or engineer can rely on without reading all the
code. Kept under `project/contracts/`, one file per area
(`auth.md`, `export.md`, ...), each rule numbered `B-<AREA>-NNN`.

## EARS (Easy Approach to Requirements Syntax)

Every contract is one sentence built from these patterns:

| Pattern | Form | Example |
|---|---|---|
| Ubiquitous | THE SYSTEM SHALL `<behavior>` | THE SYSTEM SHALL store all timestamps in UTC. |
| Event-driven | WHEN `<trigger>`, THE SYSTEM SHALL `<behavior>` | WHEN the user clicks Export, THE SYSTEM SHALL write a CSV to the chosen path. |
| State-driven | WHILE `<state>`, THE SYSTEM SHALL `<behavior>` | WHILE offline, THE SYSTEM SHALL queue outgoing changes locally. |
| Unwanted behavior | IF `<condition>`, THEN THE SYSTEM SHALL `<behavior>` | IF login credentials are invalid, THEN THE SYSTEM SHALL show an error within 2 s without revealing which field was wrong. |
| Optional feature | WHERE `<feature enabled>`, THE SYSTEM SHALL `<behavior>` | WHERE auto-sync is enabled, THE SYSTEM SHALL sync every 5 minutes. |

Patterns combine: `WHILE offline, WHEN the user saves, THE SYSTEM SHALL ...`

## Quality bar

- **Testable:** a reviewer can write a pass/fail check from the sentence alone.
  Reject "should work correctly", "handles errors gracefully".
- **Observable:** describes behavior visible at a boundary (UI, API, file,
  network), not internal implementation (that belongs in `mechanisms/`).
- **One behavior per contract.** Split compound sentences.
- **Measurable where it matters:** timeouts, limits, formats stated explicitly.

## Contract file template (`contracts/<area>.md`)

```markdown
# Contracts: <Area>

<!-- Status: active | deprecated. Every row links implementation and test. -->
| ID | Contract | Since | Verified by |
|---|---|---|---|
| B-AUTH-001 | WHEN the user submits valid credentials, THE SYSTEM SHALL create a session and navigate to the main screen. | T-12 | tests/auth/login_test.py |
| B-AUTH-002 | IF credentials are invalid, THEN THE SYSTEM SHALL show a non-specific error within 2 s. | T-12 | tests/auth/login_error_test.py |
| B-AUTH-003 | WHILE a session is active, THE SYSTEM SHALL refresh the token 60 s before expiry. | T-41 | tests/auth/refresh_test.py |

## Notes
<!-- Area-level context: trust boundaries, related mechanisms/screens. -->
```

## Lifecycle

- **New behavior implemented** -> add a `B-` row in the same PR (link the task).
- **Behavior changed** -> edit the row; if semantics reversed, deprecate the
  old ID and issue a new one (IDs are stable references - screens, tasks, and
  tests point at them).
- **Behavior removed** -> mark the row deprecated with date and reason; do not
  delete (history matters for auditing regressions).
- A spec (`spec-workflow`, R-XXX) proposes a change; once merged, the contract
  records the new truth. Spec = plan, contract = present.
