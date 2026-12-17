-- Remove only unreferenced duplicate system accounts.
-- Never delete an account referenced by a transfer or ledger entry.

DELETE FROM accounts duplicate
USING accounts keeper
WHERE duplicate.user_id IS NULL
  AND keeper.user_id IS NULL
  AND duplicate.kind = keeper.kind
  AND duplicate.id > keeper.id
  AND NOT EXISTS (
      SELECT 1
      FROM transfers t
      WHERE t.source_account_id = duplicate.id
         OR t.dest_account_id = duplicate.id
  )
  AND NOT EXISTS (
      SELECT 1
      FROM ledger_entries le
      WHERE le.account_id = duplicate.id
  );

-- Enforce one system account per kind.
-- If referenced duplicates remain, this fails safely instead of deleting them.
CREATE UNIQUE INDEX uq_system_accounts_kind
    ON accounts (kind)
    WHERE user_id IS NULL;
