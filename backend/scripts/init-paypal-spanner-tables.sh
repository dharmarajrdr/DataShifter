#!/usr/bin/env bash
set -euo pipefail

SPANNER_HOST="${SPANNER_EMULATOR_REST_HOST:-http://localhost:9020}"
PROJECT_ID="${SPANNER_PROJECT_ID:-datashifter-local}"
INSTANCE_ID="${SPANNER_INSTANCE_ID:-test-instance}"
DATABASE_ID="${SPANNER_DATABASE_ID:-paypal-target}"

DDL_URL="${SPANNER_HOST}/v1/projects/${PROJECT_ID}/instances/${INSTANCE_ID}/databases/${DATABASE_ID}/ddl"

echo "Creating pp_wallet_accounts in Spanner emulator (${DDL_URL})..."

curl -fsS -X PATCH "${DDL_URL}" \
  -H "Content-Type: application/json" \
  -d '{
    "statements": [
      "CREATE TABLE pp_wallet_accounts (wallet_id STRING(64) NOT NULL, account_uuid STRING(64), owner_email STRING(255), owner_name STRING(255), country_code STRING(8), currency_code STRING(8), balance_amount FLOAT64, reserved_amount FLOAT64, daily_limit FLOAT64, kyc_level INT64, is_verified BOOL, wallet_status STRING(32), created_at TIMESTAMP) PRIMARY KEY (wallet_id)"
    ]
  }'

echo ""
echo "Done."
