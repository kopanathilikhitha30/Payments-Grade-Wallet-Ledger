# Reconciliation Test Report

## Environment

- Database: PostgreSQL 16
- Application: Java 21 / Spring Boot
- Test database: wallet_corruption_test
- Original database: wallet
- Test API port: 8081
- Date: 2026-12-17

## 1. Clean baseline

Reconciliation was executed against both the original database and its disposable clone.

| Run ID | Database | Checks | Problems | Status |
|---|---|---:|---:|---|
| 1 | wallet | 6 | 0 | passed |
| 2 | wallet_corruption_test | 6 | 0 | passed |
| 3 | wallet_corruption_test (updated code) | 6 | 0 | passed |

## 2. Injected corruption scenarios

Three controlled corruptions were introduced into the disposable database only.

| Scenario | Record | Modification |
|---|---|---|
| Ledger amount corruption | ledger entry 1 | Increased amount by 1 paise |
| Missing ledger entry | ledger entry 3 | Deleted entry |
| Stored balance corruption | account 14 | Increased balance by 7 paise |

The append-only ledger trigger was temporarily disabled for the test modifications and re-enabled before committing.

## 2.1 Test execution

The reconciliation endpoint was invoked using an authenticated administrator request:

```http
POST /admin/reconciliation/run
X-Admin-Token: [configured admin token]
```

The request was sent to the disposable test API at `http://localhost:8081`.

The clean baseline returned:

- HTTP success
- Checks executed: 6
- Problems detected: 0
- Status: passed

After corruption injection, the same endpoint returned three detected discrepancies. No corruption was performed against the original `wallet` database.

## 3. Corruption detection results

Reconciliation run ID: 4

| Check | Entity ID | Expected | Actual |
|---|---:|---:|---:|
| transfer_balance | 1 | 100001 | 100000 |
| stored_balance | 14 | 60000 | 60007 |
| orphan_transfer | 2 | 2 | 1 |

Result:

- Checks executed: 6
- Problems detected: 3
- Status: mismatches_found
- Acceptance criterion: exactly three discrepancies reported
- Result: PASS

## 4. Original database preservation

After the corruption test, the original database was checked.

| Table | Original record count |
|---|---:|
| accounts | 6 |
| transfers | 8 |
| ledger_entries | 12 |

The original database remained unchanged.


## 5. Conclusion

The reconciliation implementation passed the clean baseline test and detected exactly three intentionally injected discrepancies in an isolated test database.

The original `wallet` database remained unchanged throughout the corruption test.

After retaining the test evidence, the temporary API container and disposable `wallet_corruption_test` database were stopped and removed.

**Final result: PASS — reconciliation corruption acceptance test.**
