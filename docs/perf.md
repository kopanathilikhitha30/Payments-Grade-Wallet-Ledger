# Query-plan and index exercise

Run these after loading at least 1,000,000 ledger entries:
```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, transfer_id, direction, amount_paise, created_at
FROM ledger_entries
WHERE account_id = 100
ORDER BY created_at DESC, id DESC
LIMIT 50 OFFSET 100000;

EXPLAIN (ANALYZE, BUFFERS)
SELECT id, transfer_id, direction, amount_paise, created_at
FROM ledger_entries
WHERE account_id = 100
  AND (created_at, id) < (TIMESTAMPTZ '2026-01-01 00:00:00+00', 900000)
ORDER BY created_at DESC, id DESC
LIMIT 50;
```
The offset plan must walk and discard preceding rows, so latency grows with offset. Keyset
pagination starts at an indexed tuple boundary and avoids that discard work.

Nightly aggregate checks may scan large portions of the ledger; that is acceptable for a
scheduled audit if the runtime fits the batch window. Operational lookups (wallet statement,
transfer lookup, idempotency replay, per-wallet recent-transfer fraud rules) need indexes.
Indexes increase storage and write amplification, so add them for demonstrated query paths.
Record actual plans, buffers, row counts and timings from the target environment; do not
invent benchmark numbers.
