-- Deterministic volume seed outline. Execute only on a disposable database.
-- Assumes system accounts and application schema have been initialized.
-- The application-level seed runner should create users and wallets using the same
-- constraints as normal requests. This SQL generates bulk transfer/ledger rows for
-- query-plan testing only; it is not a substitute for validating business workflows.
INSERT INTO users(name, email, phone, kyc_status)
SELECT 'Seed User ' || n, 'seed' || n || '@example.test', '+910000' || lpad(n::text, 6, '0'), 'VERIFIED'
FROM generate_series(1, 1000) n
ON CONFLICT DO NOTHING;
