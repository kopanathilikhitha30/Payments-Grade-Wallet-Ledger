-- Run only against a disposable seeded database after recording a clean baseline.
-- Replace IDs with rows selected from your own seed set.
BEGIN;
UPDATE ledger_entries SET amount_paise = amount_paise + 1 WHERE id = 1001;
DELETE FROM ledger_entries WHERE id = 2002;
UPDATE accounts SET balance_paise = balance_paise + 7 WHERE id = 3003;
COMMIT;
-- POST /admin/reconciliation/run
-- Acceptance: exactly the three intended discrepancies are reported.
