# PostgreSQL isolation lab

Run two terminals:
```bash
docker compose exec db psql -U wallet -d wallet
```
Create a test wallet with a known balance, then use two psql sessions.

## Read Committed
Session A:
```sql
BEGIN ISOLATION LEVEL READ COMMITTED;
SELECT balance_paise FROM accounts WHERE id = 1;
-- Keep transaction open.
SELECT balance_paise FROM accounts WHERE id = 1;
COMMIT;
```
Session B, between A's reads:
```sql
BEGIN;
UPDATE accounts SET balance_paise = balance_paise + 100 WHERE id = 1;
COMMIT;
```
Expected: A's second statement sees B's committed value because each statement gets a
fresh snapshot under Read Committed.

## Repeatable Read
Repeat the experiment with A:
```sql
BEGIN ISOLATION LEVEL REPEATABLE READ;
SELECT balance_paise FROM accounts WHERE id = 1;
-- Run B's update and commit.
SELECT balance_paise FROM accounts WHERE id = 1;
COMMIT;
```
Expected: A sees the same snapshot value on both reads.

## Serializable
In both sessions, begin Serializable, read a shared invariant, and make writes based on it:
```sql
BEGIN ISOLATION LEVEL SERIALIZABLE;
SELECT SUM(balance_paise) FROM accounts WHERE kind = 'user_wallet';
-- Perform a write based on the read, then COMMIT.
```
Expected: PostgreSQL may abort one transaction with SQLSTATE `40001` (serialization
failure). The application must retry the whole transaction when using Serializable.

## Repeatable Read with a join
In A:
```sql
BEGIN ISOLATION LEVEL REPEATABLE READ;
SELECT a.id, a.balance_paise, u.name
FROM accounts a JOIN users u ON u.id = a.user_id
WHERE a.id = 1;
```
Commit an update to either joined row in B, then repeat A's query. A retains its transaction
snapshot for both tables.

**Evidence requirement:** replace this expected-behavior guide with timestamped command output
captured from your own PostgreSQL instance before submission.
