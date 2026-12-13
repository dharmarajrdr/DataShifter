#!/usr/bin/env bash
set -euo pipefail

SPANNER_REST_HOST="${SPANNER_REST_HOST:-localhost:9020}"
SPANNER_PROJECT="${SPANNER_PROJECT:-datashifter-local}"
SPANNER_INSTANCE="${SPANNER_INSTANCE:-test-instance}"
SPANNER_DATABASE="${SPANNER_DATABASE:-paypal-target}"
DDL_DIR="${DDL_DIR:-/Users/dharmaraj/Projects/DataShifter-e2e-sql-ddls/oracle-to-spanner/target}"
BASE_URL="http://${SPANNER_REST_HOST}/v1"

echo "Waiting for Spanner Emulator REST API at ${SPANNER_REST_HOST}..."
ready=false
for _ in $(seq 1 30); do
  code=$(curl -s -o /dev/null -w "%{http_code}" "${BASE_URL}/projects/${SPANNER_PROJECT}/instances" || true)
  if [ "$code" = "200" ] || [ "$code" = "404" ]; then
    ready=true
    break
  fi
  sleep 1
done

if [ "$ready" != true ]; then
  echo "ERROR: Spanner Emulator REST API did not become ready at ${SPANNER_REST_HOST}" >&2
  exit 1
fi

echo "Ensuring instance ${SPANNER_INSTANCE} exists..."
inst_resp=$(curl -s -w "\n%{http_code}" -X POST \
  -H "Content-Type: application/json" \
  -d "{\"instanceId\":\"${SPANNER_INSTANCE}\",\"instance\":{\"config\":\"projects/${SPANNER_PROJECT}/instanceConfigs/emulator-config\",\"displayName\":\"Test Instance\",\"nodeCount\":1}}" \
  "${BASE_URL}/projects/${SPANNER_PROJECT}/instances")
inst_code=$(echo "$inst_resp" | tail -n1)
inst_body=$(echo "$inst_resp" | sed '$d')
if [ "$inst_code" != "200" ] && [ "$inst_code" != "409" ]; then
  echo "ERROR: Failed to create instance (HTTP ${inst_code}): ${inst_body}" >&2
  exit 1
fi

echo "Ensuring database ${SPANNER_DATABASE} exists..."
db_resp=$(curl -s -w "\n%{http_code}" -X POST \
  -H "Content-Type: application/json" \
  -d "{\"createStatement\":\"CREATE DATABASE \`${SPANNER_DATABASE}\`\"}" \
  "${BASE_URL}/projects/${SPANNER_PROJECT}/instances/${SPANNER_INSTANCE}/databases")
db_code=$(echo "$db_resp" | tail -n1)
db_body=$(echo "$db_resp" | sed '$d')
if [ "$db_code" != "200" ] && [ "$db_code" != "409" ]; then
  echo "ERROR: Failed to create database (HTTP ${db_code}): ${db_body}" >&2
  exit 1
fi

if [ ! -d "$DDL_DIR" ]; then
  echo "WARNING: DDL directory not found: ${DDL_DIR}"
  exit 0
fi

echo "Applying DDL statements from ${DDL_DIR}..."
python3 - "$DDL_DIR" "${BASE_URL}/projects/${SPANNER_PROJECT}/instances/${SPANNER_INSTANCE}/databases/${SPANNER_DATABASE}/ddl" <<'PY'
import glob
import json
import os
import re
import sys
import urllib.error
import urllib.request

ddl_dir, ddl_url = sys.argv[1], sys.argv[2]
sql_files = sorted(glob.glob(os.path.join(ddl_dir, "*.sql")))

statements = []
for path in sql_files:
    with open(path, "r", encoding="utf-8") as f:
        lines = [line for line in f if not line.lstrip().startswith("--")]
    content = "".join(lines)
    for stmt in content.split(";"):
        stmt = stmt.strip()
        if re.match(r"^(CREATE\s+TABLE|CREATE\s+INDEX)\b", stmt, re.IGNORECASE):
            statements.append(stmt)

if not statements:
    print("No CREATE TABLE / CREATE INDEX statements found.")
    sys.exit(0)

def patch_ddl(stmts):
    req = urllib.request.Request(
        ddl_url,
        data=json.dumps({"statements": stmts}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="PATCH",
    )
    try:
        with urllib.request.urlopen(req) as resp:
            return resp.status, resp.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8")

created = 0
skipped = 0
for stmt in statements:
    code, body = patch_ddl([stmt])
    if code == 200:
        created += 1
    elif "Duplicate name" in body or "ALREADY_EXISTS" in body:
        skipped += 1
    else:
        print(f"ERROR applying DDL (HTTP {code}): {body}\nStatement:\n{stmt}", file=sys.stderr)
        sys.exit(1)

print(f"Spanner DDL init complete: {created} created, {skipped} already existed.")
PY
