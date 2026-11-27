# Copilot instructions – Time Deposit kata (Java)

## Scope
- Work only in `java/`. Other language folders (`c#`, `kotlin`, `python`, `typescript`) are left untouched.
- Source of truth for requirements: the root `README.md`.

## Hard constraints
- Do NOT change the public API of `TimeDeposit` (constructor, getters, `setBalance`).
- Do NOT change the signature of `TimeDepositCalculator.updateBalance(List<TimeDeposit>)`.
- Its behaviour must stay identical; `TimeDepositCalculatorTest` (characterization tests) must always pass.
- Expose exactly two REST endpoints: `GET /time-deposits` and `POST /time-deposits/update-balances`. Never add more.
- Invalid-input handling is not required; do not add it.

## Stack
- Java 17, Maven, Spring Boot, PostgreSQL, Flyway migrations.
- Tests: JUnit 5, AssertJ, Testcontainers (real PostgreSQL, no H2).
- API contract first: `openapi.yaml`, served via Swagger UI.

## Architecture (hexagonal)
- `domain`: `TimeDeposit`, interest policies, calculator. No framework imports.
- `application`: use cases and ports (e.g. `TimeDepositRepository`).
- `adapter.in.web`: REST controllers and DTOs generated from / matching the OpenAPI contract.
- `adapter.out.persistence`: JPA/JDBC repository implementing the ports.
- Dependencies point inwards only: adapters -> application -> domain.

## Design rules
- SOLID. Interest rules are one `InterestPolicy` strategy per plan type, resolved through a registry; adding a plan must not require editing existing classes.
- Prefer small classes and intention-revealing names; no abbreviations like `xs`, `a2d` in new code.
- Comment only non-obvious decisions. Every assumption made for an ambiguity gets a short comment explaining why.

## Workflow
- Test first: write or extend a failing test, then implement.
- Run `mvn test` in `java/` before every commit; the build must be green.
- Atomic commits, one logical change each, Conventional Commits (`feat:`, `refactor:`, `test:`, `docs:`, `build:`).
- End every commit message with:
  `Co-authored-by: Copilot App <223556219+Copilot@users.noreply.github.com>`
- Never push to or open PRs against `ikigai-digital`; only the fork (`origin`).

## Additional rules
- Never edit characterization tests to make them pass; stop and report instead.
- Ask before adding or changing any Maven dependency or plugin.
- Keep changes small; one conventional commit per step with green tests.
- Do not expose domain entities over HTTP; use DTOs.
- No secrets, tokens or company data in the repo or in prompts.
- Prefer the simplest design that meets the README.

## Language
- Code, comments, commit messages and docs in English.
