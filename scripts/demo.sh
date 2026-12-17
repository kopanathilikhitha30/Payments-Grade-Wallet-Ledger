#!/usr/bin/env bash
set -euo pipefail
BASE="${BASE_URL:-http://localhost:8080}"
echo "Create users and wallets using docs/api.md, then execute the demo flow."
echo "Every POST must include a unique or intentionally replayed Idempotency-Key UUID."
echo "This script intentionally does not invent IDs or credentials."
curl -fsS "$BASE/actuator/health" || true
