# Reviewer checklist and known evidence gaps

The assignment requires actual evidence, not only implementation files. Before submitting:
1. Run `mvn clean verify` and attach the complete output.
2. Run the 100 concurrent ₹10 transfers against a ₹500 balance 20 times; assert exactly
   50 succeed each run, final balance is zero, and total debits equal credits.
3. Run five sequential same-key requests and ten parallel same-key requests; assert exactly
   one transfer and byte-for-byte equivalent saved responses.
4. Send the same key with a different amount; assert HTTP 422 and no ledger movement.
5. Seed 10,000 transfers, perform the three specified corruptions, and assert exactly three
   reconciliation findings.
6. Capture the isolation lab and EXPLAIN ANALYZE plans against the target database.
7. Add a GitHub Actions workflow and confirm it is green on the submitted commit.
8. Record and attach the five-minute demo video.

Do not use production credentials or real personal data in seed files.
