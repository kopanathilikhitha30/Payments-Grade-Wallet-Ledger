# Five-minute demo recording script

This is a recording checklist; a human must capture the actual running application.

- 0:00–0:40 — `docker compose up --build`, show health and database migration.
- 0:40–1:40 — create two users, top up sender wallet, execute one peer transfer; show matching
  debit and credit ledger rows.
- 1:40–2:20 — repeat the exact request with the same `Idempotency-Key`; show same response
  and one transfer only.
- 2:20–3:00 — trigger a rule that holds a transfer; show no ledger movement before review.
- 3:00–3:45 — release/reject through admin endpoint and show status audit.
- 3:45–4:25 — run reconciliation and show persisted run report.
- 4:25–5:00 — ask a supported statement question and show answer plus source transfer IDs.
