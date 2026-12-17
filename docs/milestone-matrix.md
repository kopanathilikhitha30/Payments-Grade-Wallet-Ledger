## Evidence and submission readiness

Fraud release/rejection and reconciliation corruption detection have been implemented and tested.

The reconciliation evidence is recorded in `docs/reconciliation-test-report.md`. The corruption acceptance test ran against a disposable database and detected exactly three intended discrepancies. The original wallet database remained unchanged.

Flyway migrations V1, V2 and V3 have been verified successfully. The V3 checksum mismatch was repaired after confirming that the expected schema changes were already present in the database.

Local verification: `mvn clean verify` completed successfully on 2026-12-17.

A requirement is not considered complete solely because its code or script exists. Acceptance tests must be executed, their outputs retained, and CI must pass.

This repository is not yet certified submission-ready. Remaining acceptance work is listed above.