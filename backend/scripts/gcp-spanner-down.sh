#!/usr/bin/env bash
# ==============================================================================
# gcp-spanner-down.sh — Tear down GCP Cloud Spanner database, instance, and API
#
# Usage:
#   ./gcp-spanner-down.sh
#   ./gcp-spanner-down.sh [PROJECT_ID] [INSTANCE_ID] [DATABASE_ID]
#
# Environment variables (overridden by positional arguments if provided):
#   PROJECT_ID   (default: dharma-learn-gcp)
#   INSTANCE_ID  (default: datashifter-instance)
#   DATABASE_ID  (default: test-db)
# ==============================================================================

set -euo pipefail

PROJECT_ID="${1:-${PROJECT_ID:-dharma-learn-gcp}}"
INSTANCE_ID="${2:-${INSTANCE_ID:-datashifter-instance}}"
DATABASE_ID="${3:-${DATABASE_ID:-test-db}}"

if gcloud spanner databases describe "${DATABASE_ID}" --instance="${INSTANCE_ID}" --project="${PROJECT_ID}" >/dev/null 2>&1; then
  echo "Deleting Spanner database ${DATABASE_ID} from instance ${INSTANCE_ID}..."
  gcloud spanner databases delete "${DATABASE_ID}" \
    --instance="${INSTANCE_ID}" \
    --project="${PROJECT_ID}" \
    --quiet
else
  echo "Spanner database ${DATABASE_ID} not found on instance ${INSTANCE_ID}; skipping."
fi

if gcloud spanner instances describe "${INSTANCE_ID}" --project="${PROJECT_ID}" >/dev/null 2>&1; then
  echo "Deleting Spanner instance ${INSTANCE_ID} from project ${PROJECT_ID}..."
  gcloud spanner instances delete "${INSTANCE_ID}" \
    --project="${PROJECT_ID}" \
    --quiet
else
  echo "Spanner instance ${INSTANCE_ID} not found in project ${PROJECT_ID}; skipping."
fi

echo "Disabling spanner.googleapis.com on project ${PROJECT_ID}..."
gcloud services disable spanner.googleapis.com \
  --project="${PROJECT_ID}" \
  --quiet

echo "Spanner teardown complete for project ${PROJECT_ID}."
