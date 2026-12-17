# Schema design

## Noun inventory
| Noun | Table? | Reason |
|---|---|---|
| User | `users` | Name, email, phone and KYC status are persistent user attributes |
| Wallet | `accounts` (`kind=user_wallet`) | A user may own many currency-specific wallets |
| System account | `accounts` (`kind=system`) | Cash-in, cash-out and fee revenue share ledger behavior |
| Transfer | `transfers` | Business event, type, amount, status, timestamps and reversal link |
| Ledger entry | `ledger_entries` | Immutable debit/credit line belonging to one transfer and account |
| Idempotency key | `idempotency_keys` | Per-user request hash and exact response replay |
| Status audit | `transfer_status_audit` | Who changed status and when |
| Risk rule | `risk_rules` | Thresholds are data, not hard-coded constants |
| Risk flag | `risk_flags` | Rule outcome and optional LLM explanation |
| Reconciliation run | `reconciliation_runs` | One durable record per scheduled/manual run |
| Reconciliation problem | `reconciliation_problems` | One row per discrepancy |
| Job lock | `job_locks` | Prevent overlapping reconciliation runs |

## Cardinality
- `users 1:M accounts`: foreign key on `accounts.user_id`.
- `accounts 1:M ledger_entries`: foreign key on `ledger_entries.account_id`.
- `transfers 1:M ledger_entries`: foreign key on `ledger_entries.transfer_id`.
- `transfers 1:M transfer_status_audit`: each transition is a separate audit row.
- `transfers 1:M risk_flags`: multiple rules may flag one transfer.
- `transfers 0:1 transfers`: `reversal_of_transfer_id` points to the original transfer.
- `reconciliation_runs 1:M reconciliation_problems`.
- `users 1:M idempotency_keys`.

## Design decisions
- User and system accounts share `accounts`: the ledger needs one account foreign-key domain,
  and both account kinds participate in the same debit/credit model. `kind` and nullable
  `user_id` distinguish them.
- External attributes (email, phone) are not primary keys: they can change, may be absent,
  and are not suitable immutable row identity. Use generated BIGINT IDs; add uniqueness
  constraints to normalized email/phone where appropriate.
- Store both ledger-derived balance and a cached account balance. Ledger-only reads are
  expensive at high volume; a cached balance makes reads cheap but adds write complexity.
  Reconciliation detects drift. Ledger entries remain the audit source of truth.
- Ledger amounts are positive and `direction` is `debit` or `credit`; direction is explicit
  and amount magnitude remains positive.
- A user wallet balance is prevented from becoming negative by a database check/trigger and
  by locked transactional service validation. System accounts may go negative.
- Entries are immutable. Corrections are new reversal transfers, never UPDATE/DELETE.
- Statement index: `(account_id, created_at DESC, id DESC)` supports newest-first keyset
  traversal; offset pagination is retained for the assignment API contract.

See the Flyway migration for constraints and indexes.
