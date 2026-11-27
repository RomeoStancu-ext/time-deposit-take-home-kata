# AI-assisted development

## Tools and setup

- **GitHub Copilot (Copilot App / CLI agent)** driven step by step from a plan agreed up front.
- **Instructions file:** `.github/copilot-instructions.md` (scope, hard constraints, hexagonal layout, design rules,
  workflow, language). It is read by the agent on every session; reproducing the setup means using that file.
- **Workflow rules in that file:** characterization tests are never edited to make them pass; no new Maven dependency
  without approval; one atomic Conventional Commit per step with a green build; DTOs only over HTTP; no secrets.
- **Safety first:** the repository was scanned for threats before any code was run.

## What was delegated to the AI

- Characterization tests of the original `updateBalance` (written before any refactor).
- Strategy-per-plan refactor, registry, and policy unit tests.
- Application layer, JDBC repository, Flyway migrations, contract-first OpenAPI, controller and DTOs.
- Testcontainers integration tests and the scalability phase (`-Pperformance`).
- Drafts of the README and this file.

## What I decided or corrected

- Chose the stack and scope (Java; exactly two endpoints; no in-memory repository, no pagination, no extra error handling).
- Required that dependencies be approved before being added, and that the instructions file contain my own rules.
- Asked for a scalability phase after the first working version: large volume, N+1 check, concurrency, equivalence
  with the original calculator, index check.
- Reviewed the concurrency design and asked for explicit checks: lock released on the same connection, pool size,
  synchronisation without `sleep`, characterization tests unchanged.
- Required the documentation to state the real behaviour (batch transactions, partial failure, reads during an update).

## What the AI got wrong

- **`SKIP LOCKED` was not a safe concurrency design.** The agent claimed that `FOR UPDATE SKIP LOCKED` stopped two
  concurrent updates from applying interest twice. While writing the concurrency test it found the claim false: row
  locks only prevent simultaneous writes, so a fast second call could re-update rows the first had already committed.
  The test failed, the design was changed to a session-level advisory lock with a 409 for the second caller, and the
  tests now pass. Lesson: a concurrency claim is only worth what the test behind it proves.
- A first N+1 counter instrumented the wrong `JdbcTemplate` methods and reported 0 statements; it was replaced by a
  counting `DataSource` proxy, which reports 2.
- The plan first assumed "one transaction for the whole update"; the batched design made that false, and the
  assumption was corrected in the README, contract and code comments.
