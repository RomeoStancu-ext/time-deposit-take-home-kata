# Time Deposit Kata (Java)

Spring Boot 3 / Java 17 / PostgreSQL application with a hexagonal layout and exactly two endpoints:

| Method | Path | Description |
|--------|------|-------------|
| GET | `/time-deposits` | All deposits ordered by id, withdrawals nested (ordered by date, then id) |
| POST | `/time-deposits/update-balances` | Applies one month of interest to every deposit (204, or 409 if an update is already running) |

The contract is `src/main/resources/static/openapi.yaml`.

## Run it

Requirements: JDK 17+, Maven, Docker.

```bash
cd java
docker compose up -d db       # PostgreSQL (defaults work for local use)
mvn spring-boot:run           # Flyway creates the schema and seeds 5 demo deposits
```

Open **http://localhost:8080/docs** (Swagger UI, rendering `openapi.yaml`) and use *Try it out*, or:

```bash
curl localhost:8080/time-deposits
curl -X POST localhost:8080/time-deposits/update-balances -i
```

Connection settings come from the environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD` (see `.env.example`;
to use another password: `cp .env.example .env`, then `set -a; source .env; set +a` before running compose and the app). The app itself runs
through Maven; docker-compose only provides the database.

## Tests

| Command | What runs | Needs Docker |
|---------|-----------|--------------|
| `mvn test` | Unit tests: characterization (23), policies, equivalence vs the original calculator, use cases | No |
| `mvn verify` | Unit tests + integration tests (`*IT`, Testcontainers with a real PostgreSQL) | Yes |
| `mvn verify -Pperformance` | Everything above + the scalability phase; report in `target/performance-report.txt` | Yes |

The performance tests assert only deterministic facts (correctness, SQL statement count, one update accepted).
They never assert on timings.

## Design

- `org.ikigaidigital` (`TimeDeposit`, `TimeDepositCalculator`): shared classes, signatures unchanged.
- `interest/`: one `InterestPolicy` per plan plus an `InterestPolicyRegistry`. Adding a plan = adding one class and registering it.
- `application/`: use cases and the `TimeDepositRepository` port.
- `adapter/in/web`: controller and DTOs (domain objects are never returned over HTTP).
- `adapter/out/persistence`: JDBC repository, Flyway migrations in `db/migration`.

## Assumptions

- Unknown plan types earn no interest.
- Withdrawals are informational: they are returned by GET and do not affect interest.
- The existing floating-point arithmetic and rounding are kept for exact parity with the original `updateBalance`;
  conversion to `NUMERIC(12,2)` happens only in the persistence adapter.
- The update is **not idempotent**: each call applies one more month of interest.
- The update runs in **one transaction per batch** (500 rows), under an advisory lock for the whole run. It is
  *not* a single transaction.
- Concurrent update calls are **rejected with 409**, not queued.
- A failure midway leaves the batches already committed updated; retrying would apply interest to them again.
- A `GET` during an update can see partially updated balances (read committed).
- No pagination, no handling of invalid input (not required).

## Concurrency strategy

A PostgreSQL session-level advisory lock (`pg_try_advisory_lock`) is held on one dedicated connection for the whole run
and released in a `finally` on that same connection. If the process dies, PostgreSQL releases it when the session closes.
Because the lock lives in the database, it also protects against several application instances.

Row locks alone were not enough. An earlier version used `FOR UPDATE SKIP LOCKED`; the concurrency test showed that a
second call could re-update rows the first had already committed, applying interest twice (see `AI.md`). Rows are now
locked with plain `FOR UPDATE` in id order, one transaction per batch, so there is no deadlock.

Documented in: Javadoc of `JdbcTimeDepositRepository#updateAllBalances`, the `TimeDepositRepository` port, and `openapi.yaml`.

**Connection pool:** `spring.datasource.hikari.maximum-pool-size` is set to 10 (`application.yml`). An update needs at
least 2 connections (the lock plus the batches), and `GET` requests need others while it runs.

## Measurements

Indicative orders of magnitude from one run on an Apple M1 Max (32 GB), JDK 21, PostgreSQL 16 in Docker, 200,000 deposits
with 400,000 withdrawals. Not thresholds; expect variation.

| Scenario | Result |
|----------|--------|
| `update-balances` | ~4.7 s in 400 batches of 500 rows; peak heap growth ~48 MB |
| `GET /time-deposits` (`findAll`) | ~0.5 s; peak heap growth ~170 MB (everything is materialised) |
| SQL statements for `GET` | 2, for both 10 and 5,000 deposits (no N+1) |
| `withdrawals WHERE timeDepositId = ?` | Index scan ~0.03 ms with `idx_withdrawals_time_deposit_id`; seq scan ~12 ms without it |

`findAll` reads all withdrawals in one query, so it does not use that index; the index serves per-deposit lookups.

## Limits and next steps

1. **Pagination** of `GET /time-deposits`: today memory grows linearly with the table.
2. **Idempotency and resumability:** store the last processed interest period on each row (e.g. `last_interest_period`).
   An update would then skip rows already processed, so a retry after a mid-run failure is safe and a repeated call
   does nothing.
3. Optional: `Retry-After` header and an error body on 409.
4. A consistent snapshot for reads during an update (e.g. a `REPEATABLE READ` read, or reading only finished periods).
