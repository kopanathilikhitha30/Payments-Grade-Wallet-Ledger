# Payments-Grade Wallet Ledger (Java)

A Spring Boot + PostgreSQL implementation scaffold for the supplied five-milestone assignment.
Money is represented as integer paise (`BIGINT`/Java `long`), never floating point.

## Stack
- Java 21, Spring Boot 3.4, Maven
- PostgreSQL 16, Flyway migrations
- JDBC (`JdbcTemplate`) for visible SQL and row-locking behavior
- Docker Compose

## Run
```bash
docker compose up --build
```
The API is exposed on `http://localhost:8080`. PostgreSQL is exposed on `localhost:5432`.
Configure secrets through `.env`; `.env.example` documents the local defaults. Do not use
these defaults outside local development.

## Important implementation notes
- Transfer operations must run in one database transaction.
- Account rows are locked in ascending `account_id` order before balances are re-read.
- A balanced transfer is represented by two or more immutable ledger rows.
- Client idempotency is scoped to `(user_id, key)` and request bodies are SHA-256 hashed.
- The database is the source of truth. A cached account balance is reconciled against ledger sums.
- The LLM is not allowed to generate or execute SQL. Statement question intent is validated,
  and the application runs parameterized, caller-scoped queries.

## API and local demo flow
Use the API endpoints in `docs/api.md`. For every POST include a UUID `Idempotency-Key`.
Amounts are integer paise: ₹10 = `1000`.

1. Create a user and wallet.
2. Top up the wallet.
3. Transfer to another user's wallet.
4. Repeat the same transfer request with the same idempotency key.
5. Trigger reconciliation using the admin endpoint.
6. Submit a statement question.

## Build and test
```bash
mvn clean verify
```
The concurrency and database integration tests require PostgreSQL. The default Maven test
suite uses Testcontainers where Docker is available. If Docker is unavailable, those tests
will be skipped by the configured assumptions; do not interpret a skipped integration test
as a passing acceptance test.

## Assignment coverage and verification status
See `docs/milestone-matrix.md`. The source bundle is an implementation baseline and supporting
submission materials; the reviewer must run the full acceptance suite against PostgreSQL.
Do not claim the 20-run stampede, corruption acceptance, 100-way idempotency, EXPLAIN ANALYZE,
or demo-video requirements are verified until the corresponding commands have been executed
in the target environment and their output captured.

## Assumptions
- All wallet accounts use INR.
- Amounts are positive whole paise.
- A transfer may contain more than two ledger entries (for example, a fee).
- System accounts may have negative balances; user wallet accounts may not.
- The API's user identifier is the authenticated principal in production. The local assignment
  profile uses an explicit user ID header for demonstration only and must be replaced by
  real authentication before deployment.
