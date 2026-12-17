# Assignment coverage matrix

| Requirement | Project location | Status / verification required |
|---|---|---|
| PostgreSQL 15+, integer paise | Flyway schema, `BIGINT` amounts | Implemented in schema |
| Users, multiple wallets, system accounts | `V1__wallet_schema.sql` | Schema included |
| Transfers and immutable double-entry ledger | `V1__wallet_schema.sql`, `WalletService` | Core path included; run DB tests |
| Non-negative user wallet | DB constraint + service validation | Verify under concurrent load |
| Idempotency replay and body mismatch | `IdempotencyService` | Review and wire every POST route before submission |
| Balance and newest-first statement | `WalletController` | Verify pagination and ownership |
| Nightly reconciliation and mismatch reports | `ReconciliationService`, scheduler | Run exact 3-corruption acceptance test |
| Fraud rules and held transfers | Risk schema/service extension point | Complete rules and release/reject flow against brief |
| Status audit | Transfer status audit schema | Verify every status transition path |
| Statement Q&A | Q&A service extension point | Complete all four intents, mock LLM and injection test |
| Isolation lab | `docs/isolation.md` | Replace illustrative output with captured local psql output |
| 100 concurrent transfers × 20 runs | integration test harness to add | Must execute and capture all 20 runs |
| 5 repeated idempotent requests | integration test harness to add | Must execute |
| 10 parallel same-key requests | integration test harness to add | Must execute |
| Reconciliation corruption test | SQL script below | Must execute and assert exactly 3 findings |
| Seed 1,000 users / 2,000 wallets / 100,000 transfers | `scripts/seed.sql` | Execute and record runtime |
| EXPLAIN ANALYZE at 1M ledger rows | `docs/perf.md` | Capture plans on target DB |
| 5-minute demo video | `docs/demo-script.md` | Human recording required |

This matrix intentionally distinguishes code/schema scaffolding from acceptance evidence.
A repository is not submission-ready merely because it contains a test or script: run it,
save the output, and ensure CI reports success.
