# API contract

All POST requests require `Idempotency-Key: <UUID>`. Amounts are integer paise.

| Method | Path | Purpose |
|---|---|---|
| POST | `/users` | Create user and initial wallet |
| POST | `/users/{userId}/wallets` | Create another INR wallet |
| GET | `/users/{userId}/wallets` | List user's wallets |
| GET | `/wallets/{walletId}/balance` | Fetch balance (owner-scoped) |
| GET | `/wallets/{walletId}/statement?limit=50&offset=0` | Newest-first statement |
| POST | `/wallets/{walletId}/topups` | Top up from cash-in system account |
| POST | `/transfers` | Peer transfer |
| POST | `/wallets/{walletId}/withdrawals` | Withdraw to cash-out system account |
| POST | `/transfers/{transferId}/reverse` | Create compensating reversal |
| POST | `/admin/reconciliation/run` | Run reconciliation |
| POST | `/admin/transfers/{transferId}/release` | Release held transfer |
| POST | `/admin/transfers/{transferId}/reject` | Reject held transfer |
| POST | `/users/{userId}/statement/ask` | Ask supported natural-language question |

## Error shape
```json
{"code":"INSUFFICIENT_FUNDS","message":"Insufficient funds","request_id":"..."}
```

The local development profile may use `X-User-Id` to simulate the authenticated caller.
Never trust a user ID supplied in the request body as authorization. Replace the local
identity adapter with authenticated principals before deployment.
